# Inicio — Android TV launcher

A lightweight home screen for Android TV, written in Kotlin with Jetpack Compose for TV.

## Features

- **Favourites**: your apps as large tiles, with a menu to move them, remove them from the favourites or open their app info.
- **All apps**: every installed TV app in one screen.
- **HDMI inputs**: one tile per HDMI port with its connection state, opening the input directly.
- **Top bar**: clock and shortcuts to Wi-Fi, Bluetooth and the system settings.
- Smooth transitions between screens and a light memory footprint.
- The interface is in Spanish.

## Requirements

- Android TV 11 or later (API 30+).
- JDK 17 and the Android SDK to build it.

## Build

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

The release build is signed with the debug key, so it is meant for sideloading on your own devices.

## License

The code is licensed under the [MIT License](LICENSE). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for the icons.
