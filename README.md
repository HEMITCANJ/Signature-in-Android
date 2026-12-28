English | [简体中文](README_ZH.md)

# signature in Android

An offline, lightweight Android APK signer with a Material 3 interface. PKCS#12 keystores are stored in the app-private directory and encrypted with an Android Keystore AES-GCM key.

## Features

- Create RSA 2048 signing keys with a custom alias, certificate name, password, and validity.
- Sign `.apk` files using a selected PKCS#12 keystore.
- Select APK Signature Scheme v1, v2, v3, v4, or combinations. v4 creates a companion `.idsig` file.
- All signing is local. No network permission is requested.
- Android 7.0+ (no maxSdk cap; intended for Android 17 and later), targetSdk 34, versionCode 5, versionName `0.0.2b2-dock`.

Open this directory in Android Studio (Android SDK 35 and JDK 17 required). No Gradle Wrapper JAR is included; use Android Studio sync or configure a local Gradle installation. License: GPL-3.0; see [LICENSE](LICENSE).

**Security:** Back up important keystores safely. Clearing app data or losing the device keystore makes encrypted keys unrecoverable. Re-signing changes the signer identity and cannot preserve the original developer signature.

## GitHub Actions

`.github/workflows/android.yml` uses the Android SDK preinstalled on the GitHub Ubuntu runner, explicitly installs `platform-tools`, the Android 35 platform, and `build-tools;35.0.0`, then builds and uploads a debug APK on pushes, pull requests, and manual runs. A `v*` tag additionally uploads an unsigned release APK. No release signing secret is stored in CI; sign release artifacts separately.

## Personalization

The settings screen supports a local background image, card opacity, Android 12+ Monet dynamic colors or preset theme colors, and APK output location. External folders are granted through Android's system folder picker. `Download/apks` creates an `apks` child under the user-authorized Download folder. Signing keys always remain encrypted in app-private storage.
