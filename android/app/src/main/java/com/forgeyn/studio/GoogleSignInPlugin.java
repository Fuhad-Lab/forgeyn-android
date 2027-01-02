package com.forgeyn.studio;

import android.os.CancellationSignal;
import android.util.Log;
import androidx.appcompat.app.AppCompatActivity;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.GetCredentialInterruptedException;
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException;
import androidx.credentials.exceptions.GetCredentialUnsupportedException;
import androidx.credentials.exceptions.NoCredentialException;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

/**
 * GoogleSignIn — THE NATIVE GOOGLE SIGN-IN LANE (owner order 2027-01-02:
 * replace the Custom-Tab OAuth round-trip INSIDE THE APP with Android
 * Credential Manager / the Google ID token).
 *
 * THE CONTRACT (the web page calls this through the Capacitor bridge — the
 * shell loads https://forgeyn.com/app, so the page is the caller):
 *
 *   window.Capacitor.Plugins.GoogleSignIn.signIn({ serverClientId, nonce })
 *     → resolves { idToken }                    (a Google ID token, JWT)
 *     → rejects  { message, code }              (a TYPED failure — see below)
 *
 *  • serverClientId — the OAuth client ID Google issues the token FOR. Per
 *    Google's and Supabase's Android guides this is the WEB application
 *    client ID (the audience GoTrue validates), never a secret. The page
 *    reads it from NEXT_PUBLIC_GOOGLE_WEB_CLIENT_ID — nothing is hardcoded
 *    in the shell.
 *  • nonce — the value Google embeds in the ID token's `nonce` claim. The
 *    platform follows Supabase's nonce law: the page keeps the RAW nonce
 *    for the backend and hands this plugin its SHA-256 hash (lowercase
 *    hex); GoTrue re-hashes the raw value and compares it to the claim —
 *    a replayed token from another sign-in can never match. A nonce is
 *    REQUIRED here (fail closed): the platform never issues a token
 *    without replay protection.
 *
 * WHAT LEAVES THE APP: only the ID token, to the page, once. It is never
 * logged and never persisted (no storage on this side at all). The page
 * hands it to the platform's own lane (auth-session edge → backend →
 * GoTrue's id_token grant), where the device judge runs like every other
 * sign-in.
 *
 * THE ERROR CODES (the page branches on `code`):
 *   invalid_argument — the caller's parameters are missing/empty.
 *   cancelled         — the user dismissed Google's account sheet.
 *   no_credentials    — no Google account is available on this device.
 *   unavailable       — Credential Manager / Google Play services cannot
 *                      run here (missing, outdated, misconfigured, or the
 *                      request was interrupted).
 *   sign_in_failed    — anything else (an unreadable or empty Google
 *                      response, an unexpected exception).
 */
@CapacitorPlugin(name = "GoogleSignIn")
public class GoogleSignInPlugin extends Plugin {

    private static final String TAG = "GoogleSignIn";

    public static final String ERROR_CANCELLED = "cancelled";
    public static final String ERROR_NO_CREDENTIALS = "no_credentials";
    public static final String ERROR_UNAVAILABLE = "unavailable";
    public static final String ERROR_INVALID_ARGUMENT = "invalid_argument";
    public static final String ERROR_SIGN_IN_FAILED = "sign_in_failed";

    /** The one method: run Google's ID-token flow on the Activity. */
    @PluginMethod
    public void signIn(PluginCall call) {
        final String serverClientId = call.getString("serverClientId", "");
        final String nonce = call.getString("nonce", "");
        if (serverClientId == null || serverClientId.trim().isEmpty()) {
            call.reject("A Google server client ID is required.", ERROR_INVALID_ARGUMENT);
            return;
        }
        if (nonce == null || nonce.trim().isEmpty()) {
            call.reject("A sign-in nonce is required.", ERROR_INVALID_ARGUMENT);
            return;
        }
        final AppCompatActivity activity = getActivity();
        if (activity == null || activity.isFinishing()) {
            call.reject("The sign-in screen is not available right now.", ERROR_UNAVAILABLE);
            return;
        }

        // Credential Manager shows system UI: drive it from the Activity on
        // the main thread (the plugin method itself runs on Capacitor's
        // plugin thread), and deliver the callback on the main executor.
        // Capacitor's resolve/reject are thread-safe by design.
        activity.runOnUiThread(
            () -> requestIdToken(activity, call, serverClientId.trim(), nonce.trim())
        );
    }

    private void requestIdToken(
        final AppCompatActivity activity,
        final PluginCall call,
        final String serverClientId,
        final String nonce
    ) {
        try {
            final CredentialManager credentialManager = CredentialManager.create(activity);

            // THE FULL GOOGLE SHEET: not filtered to accounts that already
            // signed in to this app — first launch IS the sign-up door, and
            // the sheet itself offers "add another account".
            final GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setNonce(nonce)
                .build();

            final GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build();

            credentialManager.getCredentialAsync(
                activity,
                request,
                new CancellationSignal(),
                activity.getMainExecutor(),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        handleResult(call, response);
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        handleError(call, e);
                    }
                }
            );
        } catch (Exception e) {
            // Play services absent/broken on this device can surface as a
            // plain runtime exception here — same typed answer as the
            // unsupported case. Never the exception's text: it is not
            // user-facing and may name device internals.
            Log.w(TAG, "Credential Manager could not start: " + e.getClass().getSimpleName());
            call.reject(
                "Google sign-in is not available on this device. Please update Google Play services and try again.",
                ERROR_UNAVAILABLE
            );
        }
    }

    private void handleResult(PluginCall call, GetCredentialResponse response) {
        final Credential credential = response.getCredential();
        if (credential == null || !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
            call.reject("Google did not return a sign-in credential. Please try again.", ERROR_SIGN_IN_FAILED);
            return;
        }
        final GoogleIdTokenCredential googleId;
        // NOTE: googleid 1.2.1's createFrom() throws GoogleIdTokenParsingException at
        // runtime WITHOUT declaring it (Kotlin has no checked exceptions — javac
        // live-rejected the narrower catch as "never thrown in body"). The broad
        // catch covers it and every other parse failure shape (the documented
        // IllegalArgumentException included) with the same honest rejection.
        try {
            googleId = GoogleIdTokenCredential.createFrom(credential.getData());
        } catch (Exception e) {
            Log.w(TAG, "Unreadable Google ID token response: " + e.getClass().getSimpleName());
            call.reject("Google returned an unreadable sign-in response. Please try again.", ERROR_SIGN_IN_FAILED);
            return;
        }
        final String idToken = googleId.getIdToken();
        if (idToken == null || idToken.isEmpty()) {
            call.reject("Google did not return a sign-in token. Please try again.", ERROR_SIGN_IN_FAILED);
            return;
        }
        // THE HANDOFF: the ID token goes to the page exactly once, and is
        // never logged on this side.
        JSObject ret = new JSObject();
        ret.put("idToken", idToken);
        call.resolve(ret);
    }

    private void handleError(PluginCall call, GetCredentialException e) {
        if (e instanceof GetCredentialCancellationException) {
            call.reject("Sign-in was cancelled.", ERROR_CANCELLED);
            return;
        }
        if (e instanceof NoCredentialException) {
            call.reject(
                "No Google account is available on this device. Add a Google account in Settings, then try again.",
                ERROR_NO_CREDENTIALS
            );
            return;
        }
        if (
            e instanceof GetCredentialUnsupportedException ||
            e instanceof GetCredentialProviderConfigurationException ||
            e instanceof GetCredentialInterruptedException
        ) {
            Log.w(TAG, "Credential Manager unavailable: " + e.getClass().getSimpleName());
            call.reject(
                "Google sign-in is not available on this device right now. Please update Google Play services and try again.",
                ERROR_UNAVAILABLE
            );
            return;
        }
        Log.w(TAG, "Credential Manager failed: " + e.getClass().getSimpleName());
        call.reject("Google sign-in failed. Please try again.", ERROR_SIGN_IN_FAILED);
    }
}
