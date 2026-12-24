<p align="center">
  <img src="docs/images/hero-banner.jpg" alt="OpenDoc Scanner — Offline-First Android Document Scanner & PDF Workstation" width="100%" />
</p>

<p align="center">
  <strong>English</strong> &nbsp;|&nbsp; <a href="README.id.md">Bahasa Indonesia</a>
</p>

# OpenDoc Scanner (`com.opendoc.scanner`)

100% clean-room, offline-first Android document scanner and PDF workstation built with Kotlin, Jetpack Compose (Material 3), CameraX, C++17 NDK Computer Vision (`libopendoc_cv.so`), Apache PDFBox-Android, Tesseract4Android LSTM (bundled `eng` + `ind`), Clean-Room ECMA-376 OOXML exporters, ZXing, and NanoHTTPD Wi-Fi LAN portal.

- **Zero watermarks** — full-resolution output by default
- **Zero paywalls** — zero subscriptions, zero billing SDKs
- **Zero tracking** — zero ads, zero analytics, zero mandatory cloud servers

> **Download APK:** Grab the latest signed release from [GitHub Releases](https://github.com/JubanDewan/OpenDocScanner/releases) (Android 8.0+ / API 26, `arm64-v8a` / `armeabi-v7a` / `x86_64`).

---

## Interface Preview

Designed with an Editorial Minimalist system ([DESIGN.md](DESIGN.md)) in Warm Paper (Light) and Deep Ink Slate (Dark) Material 3 themes:

<p align="center">
  <img src="docs/images/app-screens-showcase.jpg" alt="OpenDoc Scanner UI Showcase — Document Library, Live C++17 Edge Scan, and Dark Mode PDF Suite" width="100%" />
</p>

---

## Key Features

<p align="center">
  <img src="docs/images/tools-ecosystem.jpg" alt="OpenDoc Scanner Offline Tools Ecosystem" width="100%" />
</p>

- **Capture & Specialized Modes (`feature:camera`)** — Smart Scan, Batch Scan, ID Cards & Passports (A4 composite), Book Mode (2-page split), Slides/PPT, Whiteboard, Exam Paper cleanup, and Timestamp Camera.
- **Native C++17 Computer Vision (`core:cv`)** — Auto edge quad detection, perspective warp, glare/shadow filters, Smart Erase inpainting, old photo restoration, and segmentation via `libopendoc_cv.so`.
- **Full PDF Workstation (`core:pdf`, `feature:pdftools`)** — View & edit, merge, split/extract pages, DPI compression, AES-256 password encrypt/decrypt, e-signatures & stamps, optional user watermarks, long-image stitch, and multi-page collages.
- **Offline OCR & Office Export (`core:ocr`, `core:office`)** — Bundled Tesseract LSTM (`eng` + `ind`), Table-to-Excel (`.xlsx`/`.csv`), Receipt parser, Formula-to-LaTeX, and clean-room OOXML export (`.docx`, `.xlsx`, `.pptx`).
- **Local PC Transfer (`core:lan`)** — Built-in NanoHTTPD Wi-Fi LAN portal with QR code and one-time PIN for direct browser downloads on the same network.

---

## Architecture

<p align="center">
  <img src="docs/images/offline-architecture.jpg" alt="OpenDoc Scanner Modular On-Device Architecture Pipeline" width="100%" />
</p>

---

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
