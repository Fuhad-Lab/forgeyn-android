import type { CapacitorConfig } from '@capacitor/cli';

/**
 * THE FORGEYN STUDIO ANDROID SHELL — the Capacitor 9 native wrapper.
 *
 * THE LIVE-UI LAW (owner order 2026-12-30: "The app must look like a
 * standard native application, not a browser… even though it is one"):
 * the app loads https://forgeyn.com/app (the app's OWN screen — no
 * marketing landing, auth-first, bottom-docked chat bar) in the native
 * WebView with the Capacitor bridge injected, so the plugins below
 * answer from the page itself. The bundled www/ is the native shell's
 * OWN surfaces: the offline screen (server unreachable — the honest
 * native fallback, never a browser error) and the boot screen.
 *
 * OTA: @capgo/capacitor-updater in autoUpdate mode against our OWN
 * backend endpoint (POST /api/app/update — the manifest protocol), so
 * the bundled shell updates over the air without a Play Store release.
 */
const config: CapacitorConfig = {
  appId: 'com.forgeyn.studio',
  appName: 'Forgeyn Studio',
  webDir: 'www',
  server: {
    url: 'https://forgeyn.com/app',
    // THE OFFLINE LAW: when the remote app is unreachable, the bundled
    // offline screen answers (a native-feel retry page — never a raw
    // WebView error).
    errorPath: 'offline.html',
    cleartext: false,
    androidScheme: 'https',
  },
  android: {
    allowMixedContent: false,
    minWebViewVersion: 60,
    webContentsDebuggingEnabled: false,
  },
  plugins: {
    SplashScreen: {
      launchShowDuration: 1200,
      backgroundColor: '#161514',
      showSpinner: false,
      splashFullScreen: true,
      splashImmersive: true,
    },
    StatusBar: {
      // THE NATIVE STATUS BAR: matches the MUI theme's canvases (the
      // page re-syncs it live on every theme flip — app-mode.ts).
      style: 'DARK',
      backgroundColor: '#161514',
      overlaysWebView: true,
    },
    Browser: {},
    PushNotifications: {
      presentationOptions: ['badge', 'sound', 'alert'],
    },
    CapacitorUpdater: {
      // OTA against THE SITE'S OWN ORIGIN (the manifest is served from
      // the app-releases storage through /api/app/update — the capgo
      // autoUpdate protocol: { version, url }). The app only ever knows
      // forgeyn.com; backend moves can never break updates.
      autoUpdate: {
        endpoint: 'https://forgeyn.com/api/app/update',
        autoDeleteFailed: true,
        updateDeadline: '30000',
      },
      resetWhenUpdate: true,
    },
  },
};

export default config;
