# Kumpulan AI

Aplikasi hub AI all-in-one dengan antarmuka futuristik berbahasa Indonesia: obrolan multi-AI (27 penyedia + mode paralel hingga 3 AI), pencarian web real-time, analisis file, Studio Gambar open-source, Studio Suara (TTS & dialog), Studio Animasi 60fps/video, pratinjau langsung HTML/SVG, template prompt, dan shortcut `Ctrl+K`.

## Cara Download dari GitHub Actions

1. Push/sync proyek ini ke repository GitHub Anda.
2. Buka tab **Actions** di repository GitHub Anda.
3. Pilih workflow **Build & Package Kumpulan AI** yang sudah selesai (centang hijau).
4. Scroll ke bagian **Artifacts**, lalu unduh:
   - **`kumpulan-ai-build`** — paket hasil build siap jalan (`dist/` + `server.ts` + konfigurasi).
   - **`kumpulan-ai-source`** — source code lengkap untuk pengembangan ulang.

Jika Anda membuat tag versi (misalnya `git tag v1.0.0 && git push origin v1.0.0`), GitHub Actions otomatis membuat halaman **Releases** berisi kedua file `.zip` tersebut.

## Cara Menjalankan secara Lokal

Prasyarat: **Node.js 20+** (disarankan Node.js 22).

```bash
# 1. Install dependensi
npm install

# 2. Siapkan file environment
cp .env.example .env
# Edit .env dan isi GEMINI_API_KEY="kunci_gemini_anda" (opsional untuk penyedia lain)

# 3. Jalankan mode produksi (setelah build)
npm run build
NODE_ENV=production npm start
```

Untuk mode pengembangan:

```bash
npm run dev
```

Aplikasi akan berjalan di `http://localhost:3000`.

## Script Tersedia

- `npm run dev` — menjalankan server Express + Vite di port 3000.
- `npm run build` — membuat build produksi yang sudah dioptimalkan di folder `dist/`.
- `npm run start` — menjalankan server aplikasi (`tsx server.ts`).
- `npm run lint` — pemeriksaan tipe TypeScript (`tsc --noEmit`).
