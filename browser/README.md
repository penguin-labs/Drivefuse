# Citrus Dev Browser (Android)

A separate Android browser app in the existing Drivefuse repository. The original Drivefuse file-manager project is unchanged.

## Features
- Multi-tab browsing (up to 12 tabs), restore tab URLs after relaunch
- Dark modern UI with address/search bar, tab strip and bottom navigation
- Bookmarking, history, HTML5 storage, file uploads and DownloadManager downloads
- Toggle desktop user-agent, find in page, share, clear website data
- Native developer panel: JavaScript Console (logs and expressions), DOM element HTML/computed style by CSS selector, network **request URL/method** log, page source/scripts/styles list, and local/session storage
- Optional **On-page** Eruda UI from jsDelivr for interactive DOM editing, CSS, console, and additional debugging (internet and site's content security policy may restrict its injection)
- For the **full** Chrome DevTools experience, connect a desktop Chrome browser to the **debug build** with USB remote debugging and chrome://inspect; Android WebView does not ship the desktop DevTools UI inside its own surface.

## Important limitations
This is a WebView browser, not a Chromium fork and not a drop-in replacement for the complete Kiwi extension ecosystem. The native network panel sees request URLs/methods, not all response headers, HTTP status codes or response bodies. WebView content security policy may prevent Eruda injection. Websites and extension APIs that require a full Chromium browser may not function. Downloads on Android 8/9 are saved to the app-specific external downloads directory.

## Build
Use Java 17, Android SDK Platform 35, Gradle 8.10.2 (automatically installed on CI), Android Gradle Plugin 8.7.3.

From the repository root:
    gradle -p browser assembleDebug
APK: browser/build/outputs/apk/debug/*.apk

GitHub Actions: workflow **Citrus Browser APK**, artifact **Citrus-Dev-Browser-APK**. The upload contains a debug APK; it is not Play Store signed.

## Security
Website JavaScript is enabled; webview file access and mixed HTTP/HTTPS content are blocked. SSL errors cancel rather than bypass warnings. Native file chooser requires a user action. Camera/mic permission requests are denied by default. App does not have a JavaScript-to-Android interface. Debug APKs enable Chromium remote WebView inspection; do not use a debugging build for sensitive browsing.

## Upstream
The optional embedded inspector is Eruda: https://github.com/liriliri/eruda. Loaded from https://cdn.jsdelivr.net/npm/eruda/eruda.min.js when the user presses the on-page tools button.

## Direct APK download
When the GitHub Actions release-publishing step succeeds, download `Citrus-Dev-Browser-v0.1.0-debug.apk` from the `citrus-dev-v0.1.0` GitHub Release. Alternatively, download and unzip the workflow's APK artifact.


## v0.2 improvements
- Revamped dark tab navigation and expandable developer panel.
- Network rows are selectable for **Headers / Payload / Response / Timing** detail sections.
- Native WebView requests include method, URL, available request headers and HTTP-error statuses; successful native response bodies/status are not exposed through this API.
- AndroidX WebKit document-start JavaScript instruments main-frame **fetch and XMLHttpRequest** calls with request metadata, response status, response headers and approximate timing. Enable **CAPTURE TEXT RESPONSES** in Network to preview returned text/JSON. Reload afterward to capture fresh requests.
- **Sensitive values are redacted**, body previews are truncated, binary requests are not stored, and captured traffic stays on-device in memory.
- Storage viewer checks individual storage areas and displays "unavailable" instead of failing all storage inspection if the website blocks storage.
- The console runs page JavaScript but is **not Chrome desktop DevTools**; Chrome-only helpers like copy() are not available.

Full HTTP status, decoded bodies, initiator stacks and low-level timing for every request are not available from Android's WebViewClient API. This version does not use a traffic-intercepting proxy or TLS bypass.
