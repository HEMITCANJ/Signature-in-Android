English | [简体中文](README_ZH.md)

# signature in Android

An offline, lightweight Android APK signer with a Material 3 interface. PKCS#12 keystores are stored in the app-private directory and encrypted with an Android Keystore AES-GCM key.

## Features

- Create RSA 2048 signing keys with a custom alias, certificate name, password, and validity.
- Sign `.apk` files using a selected PKCS#12 keystore.
- Select APK Signature Scheme v1, v2, v3, v4, or combinations. v4 creates a companion `.idsig` file.
- All signing is local. No network permission is requested.
- Android 7.0+ (no maxSdk cap; intended for Android 17 and later), targetSdk 34, versionCode 1, versionName `0.0.1ab`.

Open this directory in Android Studio (Android SDK 35 and JDK 17 required). No Gradle Wrapper JAR is included; use Android Studio sync or configure a local Gradle installation. License: GPL-3.0; see [LICENSE](LICENSE).

**Security:** Back up important keystores safely. Clearing app data or losing the device keystore makes encrypted keys unrecoverable. Re-signing changes the signer identity and cannot preserve the original developer signature.
