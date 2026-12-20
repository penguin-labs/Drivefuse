# Drivefuse 0.1

Native Android file browser for Android 8 and newer. Java and Android platform views. Early test build.

## Try it

Tap Add → Select a folder. Home lists recent changes. Files combines the immediate children of selected folders and the files returned by connected Drives. Drives opens an individual location. Tap folders to descend, hold items for details, local stars and saving copies. The menu switches themes, layout and sorting. Search filters the current view. Google Workspace documents open through their web links.

## Experimental Google Drive integration

The APK has no bundled OAuth registration. Google authorization has not been tested. Local folder browsing is independent.

1. In [Google Cloud](https://console.cloud.google.com/) create or select a project and enable Google Drive API.
2. Configure Google Auth Platform branding, audience and test accounts. Add the restricted scope https://www.googleapis.com/auth/drive.readonly under Data Access. Public use may require verification.
3. Create an Android OAuth client for package app.drivefuse with the SHA-1 fingerprint of the installed build. The standalone 0.1 test APK uses 00:E6:0E:8F:E6:38:1F:5E:FF:67:FC:92:06:4C:4D:55:20:09:1E:70. Do not put signing keys in the repo.
4. On a phone with a Google account provider, select Add → Google Drive and approve access. Repeat with a second account. This prototype uses Android AccountManager. Provider or account policies may prevent authorization even with registration. Test each account separately before relying on totals.

Storage shows a sum of reported finite account quotas and Google service usage. Shared storage plans may double count. It does not split files, pool actual quotas or automatically upload files. Large Drives can take time to list. Save a copy uses the system destination picker. Keep the app open during transfers.

## Build

Use JDK 17, Gradle 8.10.2 and Android SDK 35. Run `gradle assembleDebug signingReport` or use the Android workflow. Output is in build/outputs/apk/debug. Fresh CI builds can have different debug certificates and require separate registration and uninstalling the earlier build. Uninstalling clears local preferences.

## Privacy

Device preferences contain selected folder URIs, account names and star metadata. Drive requests go directly to Google. No analytics or custom server. Long press a location under Drives to disconnect. Remove Google authorization separately in Google Account permissions.
