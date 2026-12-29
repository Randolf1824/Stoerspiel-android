<img align="left" width="80" height="80" src="fastlane/metadata/android/en-US/images/icon.png" alt="">

# Störspiel

Table tennis training with drills, plans and a timer. Offline, no account.

[![release](https://github.com/Randolf1824/Stoerspiel-android/actions/workflows/release.yml/badge.svg)](https://github.com/Randolf1824/Stoerspiel-android/actions/workflows/release.yml)
[![License: GPL v3+](https://img.shields.io/badge/license-GPL--3.0--or--later-blue.svg)](LICENSE)

## Features

- **Drills with diagrams** – arrows on the table show stroke and spin
- **Training plans** with a timer per drill, player switch and breaks
- **Sounds with the phone locked**, so nobody has to watch the screen
- **Weekly schedule** – today's plan starts with one tap
- **Sharing** of drills and plans by QR code or file
- **Training log** with export as JSON and CSV
- **Your data is yours** – drills and plans are JSON files in a folder you choose
- **Private** – no internet permission, no account, no Google services
- English and German

## Screenshots

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="30%" alt="Today: the plan of the day">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="30%" alt="Library of drills">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="30%" alt="Plan preview">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="30%" alt="Drill editor with table diagram">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="30%" alt="Running training with timer">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="30%" alt="Weekly schedule">

## Download

Get the APK from the [latest release](https://github.com/Randolf1824/Stoerspiel-android/releases/latest).
It needs Android 8.0 or newer.

The included example drills and plans are in German.

There is also a web version that uses the same file format: [open it in your browser](https://randolf1824.github.io/Stoerspiel-web/)
or see its [repository](https://github.com/Randolf1824/Stoerspiel-web).

## Building

You need JDK 21 and the Android SDK (platform 37.1).

```bash
git clone https://github.com/Randolf1824/Stoerspiel-android.git
cd Stoerspiel-android
./gradlew :app:assembleDebug     # APK in app/build/outputs/apk/debug/
./gradlew :core:test :ui:desktopTest :app:testDebugUnitTest
```

`./gradlew :desktop:hotRun` opens a desktop preview of the screens with hot reload.

## Project layout

| Module | Content |
|---|---|
| `core` | Model, JSON format, validation and training sequence, without Android |
| `ui` | Screens in Compose Multiplatform |
| `app` | The Android app: storage, training service, camera |
| `desktop` | Preview for development, not shipped |

## Contributing

Bug reports and ideas are welcome as [issues](https://github.com/Randolf1824/Stoerspiel-android/issues).

## License

[GPL-3.0-or-later](LICENSE), with an additional attribution requirement: see [NOTICE](NOTICE).
Third-party components and their licenses are listed there as well.
