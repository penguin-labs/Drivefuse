# Finch • ARM64 Android experiment

Finch is an unofficial launcher for the **Windows x64** Discord Canary installer. The APK embeds the Winlator runtime, not Discord. It downloads the installer on your request from [Discord's testing client endpoint](https://support.discord.com/hc/en-us/articles/360035675191-Discord-Testing-Clients). It is an experimental debug build. A successful APK build does not establish that the updater, Electron, sign-in, audio or graphics work under Wine.

## .NET, shortcuts and saved installers

Use **Install / repair .NET** before running Canary setup. This starts [Wine Mono 10.1.0](https://github.com/wine-mono/wine-mono/releases/tag/wine-mono-10.1.0) from the APK. Wait for the installer to close and use Back → Exit. Compatibility with software requiring Microsoft's .NET is not guaranteed.

Open **Back → Keyboard shortcuts** in Wine. Keys go to the focused guest window. Save the installer to Downloads before uninstalling Finch. After reinstalling, create the desktop and choose **Use saved installer**. Only select your own official installer. Import checks file structure only. It does not start the file automatically or restore sign-in data.

## Using it

1. Open Finch, tap **Prepare runtime**, then **Create desktop**. Leave several GB free.
2. Tap **Download from Discord**, then **Run DiscordCanarySetup.exe**. Keep the app in the foreground. Allow time for first start.
3. Use Android Back to bring up Winlator's menu. Exit to return to Finch. Once the client is present, **Launch Discord Canary** selects the highest numbered valid app directory in the Wine profile.
4. **Open Wine desktop** starts the same prefix without Discord. The setup file is on C:. If this desktop works but the installer fails, the client is still incompatible with the environment. Do not disable Electron's sandbox or enter credentials in workarounds.

**Runtime tools** in Finch and the desktop drawer show the launcher event log, installer host/status and Android memory/storage. These native tabs are not Kiwi Browser or Electron DevTools. No Discord traffic inspection, remote debugging, WebView login or token access. Clear history from the panel. App data removal deletes the desktop and installed client.

This build uses Winlator's legacy Android target and a private prefix with no default shared drive. The installer check verifies HTTPS host, download size where available and Windows file structure. It does not check an Authenticode signature. Android debug builds are for testing only. Use a trusted device. Each Actions build can have a different test signing key.

## Source and build

The repository's other apps are unchanged. On this branch the Android workflow builds only Finch. From the repository root, with JDK 17, Gradle 8.10.2, Android SDK 35, NDK 24.0.8215888, CMake 3.22.1 and zstd installed:

```sh
git clone https://github.com/brunodev85/winlator-app runtime
git -C runtime checkout 94a5a4ee02a775705d421fa45f05110baf4bcf0d
python3 finch/paths.py
curl -fLsS -o runtime/app/src/main/assets/FinchMono.msi https://github.com/wine-mono/wine-mono/releases/download/wine-mono-10.1.0/wine-mono-10.1.0-x86.msi
echo 'c88c2431890bc32cacec8d7ea70e53a5ae4b95c8c55ca6e75ef8db0e4ccf1070  runtime/app/src/main/assets/FinchMono.msi' | sha256sum -c -
python3 finch/prepare.py
gradle -p runtime :app:assembleDebug
```

The emulator smoke test checks setup, the diagnostics tabs and the availability of the download action. It also attempts a download without running the Windows installer. Network availability is reported separately. Use a fresh checkout for each build. See [the workflow](../.github/workflows/android.yml) for the complete test, build and signing checks. Source modifications in this directory are under LGPL-2.1. [Winlator source, third-party credits and licensing](https://github.com/brunodev85/winlator-app/tree/94a5a4ee02a775705d421fa45f05110baf4bcf0d). All upstream components retain their respective licenses. No affiliation with Discord, Winlator or Kiwi Browser.
