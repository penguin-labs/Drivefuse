# Finch • ARM64 Android experiment

Finch is an unofficial launcher for the **Windows x64** Discord Canary installer. The APK embeds the Winlator runtime, not Discord. It downloads the installer on your request from [Discord's testing client endpoint](https://support.discord.com/hc/en-us/articles/360035675191-Discord-Testing-Clients). It is an experimental debug build. A successful APK build does not establish that the updater, Electron, sign-in, audio or graphics work under Wine.

## Direct installation

Prepare runtime → Create desktop → Download from Discord (or Use saved installer) → Direct install → Launch Discord Canary. Only use the installer from Discord. Keep at least 750 MiB free after downloading. Direct install extracts the original Windows app and updater without running the .NET bootstrapper, does not register Windows shortcuts, and may not support updates. Wine Mono and Legacy Windows setup are optional. The emulator test checks extraction and rediscovery after restarting Finch, not client startup or sign-in.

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

Use a fresh checkout for each build. See [the workflow](../.github/workflows/android.yml) for the complete test, build and signing checks. Source modifications in this directory are under LGPL-2.1. [Winlator source, third-party credits and licensing](https://github.com/brunodev85/winlator-app/tree/94a5a4ee02a775705d421fa45f05110baf4bcf0d). All upstream components retain their respective licenses. No affiliation with Discord, Winlator or Kiwi Browser.
