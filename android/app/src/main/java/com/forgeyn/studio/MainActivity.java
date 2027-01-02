package com.forgeyn.studio;

import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // THE NATIVE GOOGLE SIGN-IN PLUGIN (the app-module plugin in
        // GoogleSignInPlugin.java). Registered BEFORE super.onCreate():
        // BridgeActivity.onCreate() builds the bridge at the END of
        // super (Capacitor 9 — load() runs inside onCreate), and
        // registerPlugin() only appends to the builder that bridge is
        // created from — a plugin registered afterwards would never reach
        // the WebView. (The Capacitor custom-code guide uses this order.)
        registerPlugin(GoogleSignInPlugin.class);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
    }
}
