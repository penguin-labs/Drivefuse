# Deskport • Experimental ARM64 Android desktop

A local Winlator 11.3 desktop using Wine and Box64. This is a compatibility layer. Windows itself, Chrome and Discord are not bundled. Windows programs can fail to install, update or open. This debug build is for testing.

1. Prepare runtime, then create the desktop. Reserve several GB of storage.
2. Start desktop opens Wine. Use Android Back to see Keyboard shortcuts, virtual keyboard, task manager and Exit. Exit to return to the launcher. Ctrl + Shift + I is delivered to the focused Windows program. Its behavior depends on that program.
3. Browse the web uses Android Chrome Custom Tabs or your browser. Use Import file to D: to copy a downloaded installer. Open My files (D:) and select a trusted EXE, or open D: in the Wine file manager. Run only trusted programs, which share access to the Wine desktop and its files. Save a copy exports files via Android's picker.
4. Download Discord for Windows fetches the standard Windows x64 installer from Discord. Run DiscordSetup.exe launches it through Wine. If setup succeeds, exit Wine to see Open Discord.exe. For .NET issues run Install / repair .NET first. The installer check verifies file structure and HTTPS download source only, not Authenticode signatures.
5. Get Chrome for Windows links to Google's website. If Windows Chrome installs in a supported location, a shortcut appears. Android browser tabs remain separate from the desktop.

App data and programs persist between normal launches. Uninstalling clears them. New debug builds can use different signing keys.



The repository's other apps are unchanged. On this branch the Android workflow builds only Deskport. From the repository root, with JDK 17, Gradle 8.10.2, Android SDK 35, NDK 24.0.8215888, CMake 3.22.1 and zstd installed:

```sh
git clone https://github.com/brunodev85/winlator-app runtime
git -C runtime checkout 94a5a4ee02a775705d421fa45f05110baf4bcf0d
python3 deskport/paths.py
curl -fLsS -o runtime/app/src/main/assets/DeskportMono.msi https://github.com/wine-mono/wine-mono/releases/download/wine-mono-10.1.0/wine-mono-10.1.0-x86.msi
echo 'c88c2431890bc32cacec8d7ea70e53a5ae4b95c8c55ca6e75ef8db0e4ccf1070  runtime/app/src/main/assets/DeskportMono.msi' | sha256sum -c -
python3 deskport/prepare.py
gradle -p runtime :app:assembleDebug
```


See [the build workflow](../.github/workflows/android.yml). Deskport modifications are LGPL-2.1. [Winlator source and credits](https://github.com/brunodev85/winlator-app/tree/94a5a4ee02a775705d421fa45f05110baf4bcf0d) and [Wine Mono source](https://github.com/wine-mono/wine-mono/releases/tag/wine-mono-10.1.0). Components retain their respective licenses.
