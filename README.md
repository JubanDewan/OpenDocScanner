# OpenDoc Scanner (`com.opendoc.scanner`)

100% clean-room, offline-first Android document scanner and PDF workstation built with Kotlin, Jetpack Compose (Material 3), CameraX, C++17 NDK Computer Vision (`libopendoc_cv.so`), Apache PDFBox-Android, Tesseract4Android LSTM (bundled `eng` + `ind`), Clean-Room ECMA-376 OOXML exporters, ZXing, and NanoHTTPD Wi-Fi LAN portal.

- Zero watermarks (full-resolution output by default)
- Zero paywalls, zero subscriptions, zero billing SDKs
- Zero ads, zero analytics, zero mandatory cloud servers

## Quick Build Commands (Windows PowerShell)

```powershell
cd OpenDocScanner

# 1. Run all automated unit & Robolectric integration tests
.\gradlew.bat :core:model:test :core:office:test :core:ocr:testDebugUnitTest :core:database:testDebugUnitTest :feature:pdftools:testDebugUnitTest :app:testDebugUnitTest

# 2. Build debug APK (ready to install immediately on Android via adb)
.\gradlew.bat :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk

# 3. Build optimized release APK (R8 minification + resource shrinking)
.\gradlew.bat :app:assembleRelease
```

## Signing a Production Release APK

```powershell
# Generate a local upload/release keystore (keep keystore & passwords private)
keytool -genkeypair -v -keystore opendoc-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias opendoc

# Sign the release APK with Android SDK Build-Tools apksigner
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" sign `
  --ks opendoc-release.jks `
  --ks-key-alias opendoc `
  --out app\build\outputs\apk\release\OpenDocScanner-v1.0.0-release.apk `
  app\build\outputs\apk\release\app-release-unsigned.apk

# Verify signature
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" verify --verbose app\build\outputs\apk\release\OpenDocScanner-v1.0.0-release.apk
```
