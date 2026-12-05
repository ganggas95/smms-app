# Phase 6 — Running Text, Audio Pra-Shalat, dan Video/Live

Status: selesai dan terverifikasi pada emulator Android TV 4K (API 36).

## Ringkasan fitur

1. **Running text** untuk kata mutiara, hadis, dan ayat pilihan; Arab opsional.
2. **Audio otomatis sebelum shalat** (Qur'an, tilawah, tarhim, sholawat) dengan offset menit,
   loop, dan berhenti tepat saat azan.
3. **Slide video/live** dengan sumber:
   - URL media langsung (HLS/DASH/MP4),
   - file video yang diunggah,
   - **YouTube Embed resmi** melalui WebView.
4. Presentasi `ROTATION` atau `TAKEOVER`, window aktif, durasi, prioritas, dan enable/disable.
5. Backup/restore ikut menyertakan audio/video upload; backup v3 tetap dapat dipulihkan.

## Database v4

Migrasi `3 → 4` menambahkan:

| Tabel | Fungsi |
|---|---|
| `inspiration_items` | konten running text |
| `media_assets` | metadata audio/video upload |
| `audio_events` | satu event per waktu shalat |
| `media_slides` | konfigurasi slide video/live |

`SlideType.MEDIA` ditambahkan. Seeder baru bersifat idempotent dan menambahkan:
- konfigurasi slide `MEDIA` untuk instalasi lama,
- lima baris `audio_events` nonaktif bawaan.

Backup schema menjadi **4**; restore menerima backup v3. Tabel baru dibersihkan saat restore v3,
lalu default MEDIA/audio diisi ulang.

## API

```text
GET/POST/PUT/DELETE /api/v1/inspirations
GET                  /api/v1/media/assets?kind=AUDIO|VIDEO
POST                 /api/v1/media/assets          (multipart)
DELETE               /api/v1/media/assets/{id}
GET                  /api/v1/media/assets/{id}/stream
GET/PUT              /api/v1/audio-events
GET/POST/PUT/DELETE  /api/v1/media-slides
```

Semua endpoint mengikuti auth sesi, CSRF, dan IP allowlist yang sudah ada.

### Validasi media

- Audio: MP3/M4A/AAC/OGG/Opus, maks. 32 MB.
- Video: MP4/WebM/M4V, maks. 128 MB.
- `MediaMetadataRetriever` memastikan file benar-benar audio/video.
- Asset yang masih dipakai event/slide tidak bisa dihapus (409).
- Direct URL wajib HTTPS; URL YouTube ditolak pada source `URL`.
- YouTube dinormalisasi ke URL embed resmi:
  - `https://www.youtube.com/watch?v=ID`
  - `https://youtu.be/ID`
  - `https://www.youtube.com/live/ID`
  - `https://www.youtube.com/embed/ID`
  - `https://www.youtube.com/embed/live_stream?channel=UC...`

## TV

### Running text

- Ticker satu baris di atas footer, hanya pada slide normal.
- Teks Arab memakai arah RTL; item digabung dengan pemisah.
- Maksimal 20 item / 8.000 karakter.
- Disembunyikan pada slide media dan priority azan/iqamah.

![Running text](assets/phase6-running-text.png)

### Audio pra-shalat

`AudioEventScheduler` memilih satu cue aktif:

```text
start = azan - leadMinutes
start <= now < azan
```

- Satu audio aktif pada satu waktu.
- Event disabled/asset hilang/tidak ada jadwal dilewati.
- Audio dihentikan saat azan atau saat cue keluar window.
- `TvMediaController` memakai ExoPlayer + audio focus.
- Audio pra-shalat mengalahkan audio video/YouTube.

Terverifikasi: audio MP3 diputar oleh `AudioTrack` (uid aplikasi) dan footer menampilkan
`Audio: Tarhim Uji · menuju Magrib`.

![Audio pra-shalat](assets/phase6-audio.png)

### Video dan YouTube

- Direct URL/file memakai ExoPlayer + `PlayerView`.
- `TAKEOVER` membuat video full-bleed tanpa header/footer/ticker.
- Priority azan/iqamah tetap di atas media.
- YouTube memakai WebView, bukan ExoPlayer.
- URL embed dimuat di dalam HTML wrapper lokal dengan:
  - `<meta name="referrer" content="strict-origin-when-cross-origin">`
  - `iframe referrerpolicy="strict-origin-when-cross-origin"`
  - base URL `https://smms.local/`
- Referer ini diperlukan sejak perubahan YouTube 2025; direct WebView tanpa referer
  menghasilkan **error 153**.
- Navigasi keluar dibatasi; file/content access dimatikan; WebView debugging dimatikan
  pada release.
- Jika WebView tidak tersedia, TV menampilkan fallback, bukan crash.

![Video takeover](assets/phase6-video-takeover.png)

Catatan YouTube:

- Autoplay bersuara bersifat best-effort; tombol/controls dapat muncul.
- Iklan, consent, dan pembatasan video milik pemilik konten tetap berlaku.
- Video tertentu dapat menampilkan error 152/152-4 (embed/region/konten), meskipun URL valid.
- Tidak ada ekstraksi stream `googlevideo`, downloader, atau pemutaran di luar embed resmi.
- Pada emulator, permukaan video WebView kadang tidak tertangkap `screencap` (area hitam),
  tetapi audio track aktif. Uji visual akhir sebaiknya dilakukan di TV fisik.

Dokumentasi resmi:
- [YouTube IFrame Player API](https://developers.google.com/youtube/iframe_api_reference)
- [YouTube API Client Identity and Credentials](https://developers.google.com/youtube/terms/required-minimum-functionality#api-client-identity-and-credentials)
- [ExoPlayer troubleshooting](https://developer.android.com/media/media3/exoplayer/troubleshooting)

## Dashboard

Halaman baru di grup **Konten**:

- `/inspirations` — CRUD, preview ticker, urutan, aktif/nonaktif.
- `/audio` — upload audio, preview, aturan lima waktu shalat, offset, loop.
- `/media` — upload video, direct URL, YouTube Embed, window aktif, prioritas,
  `ROTATION`/`TAKEOVER`.
- `/display` — kartu **Video / Live** pada rotasi slide.

![Dashboard inspirasi](assets/phase6-dashboard-inspirations.png)
![Dashboard audio](assets/phase6-dashboard-audio.png)
![Dashboard media](assets/phase6-dashboard-media.png)
![Dashboard tampilan](assets/phase6-dashboard-display.png)

## Backup/restore

- Backup menyertakan `files/display` dan `files/media`.
- Batas total backup 512 MB.
- Restore mempertahankan subdirektori `media/audio` dan `media/video`.
- Backup v3 (tanpa tabel konten) tetap diterima; tabel baru dikosongkan lalu default
  MEDIA/audio dibuat.
- Safety backup tetap dibuat sebelum restore.

## Verifikasi

- Unit test: **146** lulus.
- Instrumented test: **26** lulus (termasuk migrasi v1→v4, v2→v4, v3→v4 dan backup media).
- Lint: **0 error, 30 warning** (warning lama/Exif/vektor; tidak ada error).
- `assembleDebug` (49 MB) dan `assembleRelease` (5,5 MB, R8) lulus.
- Dashboard `typecheck` dan `build` lulus.

Perintah:

```bash
pnpm --dir dashboard-web run typecheck
pnpm --dir dashboard-web run build
GRADLE_USER_HOME="$PWD/.gradle-user" \
  ~/.gradle/wrapper/dists/gradle-9.6.0-bin/42k10rwplmzkhuboz9kdazi7s/gradle-9.6.0/bin/gradle \
  :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug \
  :app:assembleDebug :app:assembleRelease
```

## Batasan

- Tidak ada transcoding media; format harus didukung ExoPlayer/WebView.
- Tidak ada download/ekstraksi stream YouTube.
- Audio hanya satu track per shalat; belum ada playlist/audio per hari.
- Media upload disimpan lokal; belum ada CDN/cloud.
- Konten keagamaan tidak dibundel; admin mengisi sendiri.
