<p align="center">
  <img src="docs/images/hero-banner.jpg" alt="OpenDoc Scanner — Pemindai Dokumen Android Offline-First & PDF Workstation" width="100%" />
</p>

<p align="center">
  <a href="README.md">English</a> &nbsp;|&nbsp; <strong>Bahasa Indonesia</strong>
</p>

# OpenDoc Scanner (`com.opendoc.scanner`)

Pemindai dokumen Android dan *PDF workstation* 100% *clean-room* dan *offline-first* yang dibangun dengan Kotlin, Jetpack Compose (Material 3), CameraX, C++17 NDK Computer Vision (`libopendoc_cv.so`), Apache PDFBox-Android, Tesseract4Android LSTM (model bawaan `eng` + `ind`), eksportir OOXML ECMA-376 *clean-room*, ZXing, serta portal Wi-Fi LAN NanoHTTPD.

- **Tanpa watermark** — hasil ekspor resolusi penuh secara default
- **Tanpa paywall** — semua fitur terbuka gratis, tanpa langganan dan tanpa SDK pembayaran
- **Tanpa pelacakan** — bebas iklan, bebas analitik, dan tidak bergantung pada server cloud

> **Unduh APK:** Dapatkan rilis APK terbaru yang sudah ditandatangani melalui [GitHub Releases](https://github.com/JubanDewan/OpenDocScanner/releases) (Android 8.0+ / API 26, `arm64-v8a` / `armeabi-v7a` / `x86_64`).

---

## Pratinjau Antarmuka

Dirancang dengan sistem desain *Editorial Minimalist* ([DESIGN.md](DESIGN.md)) yang mendukung tema Material 3 **Warm Paper (Terang)** dan **Deep Ink Slate (Gelap)**:

<p align="center">
  <img src="docs/images/app-screens-showcase.jpg" alt="Pratinjau Antarmuka OpenDoc Scanner — Pustaka Dokumen, Scan Tepi C++17 Real-Time, dan PDF Suite Mode Gelap" width="100%" />
</p>

---

## Fitur Utama

<p align="center">
  <img src="docs/images/tools-ecosystem.jpg" alt="Ekosistem Fitur Offline OpenDoc Scanner" width="100%" />
</p>

- **Mode Pemindaian Khusus (`feature:camera`)** — Smart Scan, Batch Scan (multi-halaman), Kartu Identitas & Paspor (komposit depan-belakang A4), Mode Buku (pisah 2 halaman otomatis), Slide/PPT, Papan Tulis (*Whiteboard*), Kertas Ujian (hapus tulisan tangan), dan Kamera Timestamp.
- **Computer Vision Native C++17 (`core:cv`)** — Deteksi 4 sudut tepi otomatis, koreksi perspektif (*perspective warp*), filter pengurang bayangan/silau, *Smart Erase inpainting*, restorasi foto lama, serta segmentasi latar belakang lokal lewat `libopendoc_cv.so`.
- **PDF Workstation Lengkap (`core:pdf`, `feature:pdftools`)** — Lihat & edit PDF, gabung (*merge*), pisah/ekstrak halaman (*split*), kompresi berdasarkan DPI (`Original`, `200`, `150`, `100`), enkripsi/dekripsi kata sandi AES-256, tanda tangan elektronik & stempel, watermark kustom opsional, gabung jadi gambar panjang (*long image*), serta kolase multi-halaman A4/Letter.
- **OCR Offline & Ekspor Office (`core:ocr`, `core:office`)** — Tesseract LSTM bawaan (**Inggris `eng`** + **Indonesia `ind`**), konversi Tabel ke Excel (`.xlsx`/`.csv`), parser struk/faktur, ekstraksi rumus ke LaTeX, serta ekspor dokumen Office *clean-room* (`.docx`, `.xlsx`, `.pptx`) dan template PDF siap cetak.
- **Transfer Lokal ke PC (`core:lan`)** — Portal HTTP Wi-Fi LAN bawaan (NanoHTTPD) dengan kode QR dan PIN sekali pakai untuk mengunduh hasil pindaian langsung dari browser PC di jaringan yang sama.

---

## Arsitektur

<p align="center">
  <img src="docs/images/offline-architecture.jpg" alt="Diagram Arsitektur Modular On-Device OpenDoc Scanner" width="100%" />
</p>

---

## Perintah Build Cepat (Windows PowerShell)

```powershell
cd OpenDocScanner

# 1. Jalankan seluruh unit test & pengujian integrasi Robolectric
.\gradlew.bat :core:model:test :core:office:test :core:ocr:testDebugUnitTest :core:database:testDebugUnitTest :feature:pdftools:testDebugUnitTest :app:testDebugUnitTest

# 2. Build APK debug (siap langsung dipasang ke perangkat Android lewat adb)
.\gradlew.bat :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk

# 3. Build APK rilis teroptimasi (minifikasi R8 + penyusutan resource)
.\gradlew.bat :app:assembleRelease
```

## Menandatangani APK Rilis Produksi

```powershell
# Buat keystore rilis lokal (simpan file keystore & kata sandinya secara pribadi, jangan di-commit)
keytool -genkeypair -v -keystore opendoc-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias opendoc

# Tanda tangani APK rilis menggunakan apksigner dari Android SDK Build-Tools
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" sign `
  --ks opendoc-release.jks `
  --ks-key-alias opendoc `
  --out app\build\outputs\apk\release\OpenDocScanner-v1.0.0-release.apk `
  app\build\outputs\apk\release\app-release-unsigned.apk

# Verifikasi tanda tangan APK
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" verify --verbose app\build\outputs\apk\release\OpenDocScanner-v1.0.0-release.apk
```
