# Kumpulan AI

Aplikasi hub AI all-in-one dengan antarmuka futuristik berbahasa Indonesia: obrolan multi-AI (27 penyedia + mode paralel hingga 3 AI), pencarian web real-time, analisis file, Studio Gambar open-source, Studio Suara (TTS & dialog), Studio Animasi 60fps/video, pratinjau langsung HTML/SVG, template prompt, PWA installable, **build Android APK (Capacitor)**, dan **project Native Android Kotlin + Jetpack Compose (`native-android/`)**.

## Cara Download APK Native Kotlin (Jetpack Compose) dari GitHub Actions

1. Push/sync proyek ini ke repository GitHub Anda.
2. Buka tab **Actions** di repository GitHub Anda.
3. Pilih workflow **Build Native Kotlin Android APK** yang selesai (centang hijau).
4. Scroll ke **Artifacts**, lalu unduh **`KumpulanAI-Native-APK`**.
5. Ekstrak file `.zip` tersebut untuk mendapatkan **`KumpulanAI-Native-debug.apk`**, lalu instal di HP Android.

Anda juga bisa membuka folder **`native-android/`** langsung di Android Studio untuk pengembangan dan build lokal.

## Cara Download File APK (Capacitor) dari GitHub Actions

1. Push/sync proyek ini ke repository GitHub Anda.
2. Buka tab **Actions** di repository GitHub Anda.
3. Pilih workflow **Build Android APK (Kumpulan AI)** yang sudah selesai (centang hijau).
4. Scroll ke bagian **Artifacts**, lalu unduh **`KumpulanAI-APK`**.
5. Ekstrak file `.zip` tersebut untuk mendapatkan **`KumpulanAI-debug.apk`**, lalu pasang langsung di HP Android (aktifkan opsi *Instal aplikasi tidak dikenal* jika diminta).

> **Catatan Backend APK:** Aplikasi Android memakai server backend HTTPS agar proxy API AI berjalan aman (default mengarah ke URL aplikasi aktif). Jika nanti Anda mempublikasikan aplikasi ke URL baru, Anda bisa menggantinya langsung di dalam aplikasi lewat **Pusat Kunci API → URL Server Backend (APK / Mobile)** tanpa perlu build ulang APK, atau isi input `api_base_url` saat menjalankan workflow secara manual.

## Cara Instal Langsung Tanpa File APK (PWA)

Buka aplikasi di browser HP (Chrome/Safari) atau PC (Chrome/Edge), lalu klik tombol **Instal Aplikasi** di bagian bawah panel samping untuk memasangnya ke layar utama seperti aplikasi native.

## Cara Download Build Web dari GitHub Actions

Di tab **Actions**, workflow **Build & Package Kumpulan AI** menyediakan:
- **`kumpulan-ai-build`** — paket hasil build web siap jalan (`dist/` + `server.ts` + konfigurasi).
- **`kumpulan-ai-source`** — source code lengkap.

## Cara Menjalankan secara Lokal

Prasyarat: **Node.js 20+** (disarankan Node.js 22).

```bash
npm install
cp .env.example .env
# Isi GEMINI_API_KEY="kunci_gemini_anda" di file .env (opsional untuk penyedia lain)
npm run build
NODE_ENV=production npm start
```

Untuk mode pengembangan:

```bash
npm run dev
```

Aplikasi berjalan di `http://localhost:3000`.
