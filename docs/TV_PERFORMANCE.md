# TV Performance & Concurrency Guidelines (Google TV / Coocaa 43Q66K)

Dokumen ini mencatat optimasi performa dan batasan arsitektur yang diterapkan untuk menjaga kelancaran layar utama TV pada perangkat Google TV kelas entry/mid (target referensi: **Coocaa 43Q66K**, RAM terbatas, GPU Mali, CPU quad-core ARM).

> **Catatan untuk agent / kontributor berikutnya:** Saat menambah fitur baru pada display TV, automasi audio, atau media slide, pertahankan pola dan invarian di bawah ini agar tidak memunculkan kembali *lagging* di layar utama.

## 1. Offload Komputasi & I/O dari Main Thread (`DisplayViewModel`)
- **Ticker 1 detik selaras batas detik:** `DisplayViewModel` menjalankan loop `recompute()` pada `Dispatchers.Default` (diserialisasi dengan `Mutex`), bukan di `Dispatchers.Main.immediate`, dengan jeda `1000L - (nowMillis % 1000L)` (bukan `500ms`).
- **Larangan `File.isFile` di loop ticker:** Pengecekan keberadaan file lokal aset audio/media dilakukan **sekali** di `Dispatchers.IO` saat `mediaRepository.observeAssets()` berubah, lalu diteruskan sebagai `existingFilePaths: Set<String>` ke:
  - `AudioEventScheduler.resolve(..., existingFilePaths)`
  - `MediaSlideSelector.active(..., existingFilePaths)`
  - `DisplayFrameBuilder.build(..., existingFilePaths)`
  - Jangan memanggil `File(path).isFile` atau `File.exists()` langsung di Main Thread atau di dalam loop ticker.

## 2. Pemisahan `DisplayClockState` & Stabilitas Compose (`DisplayFrame` & `DisplayScreen`)
- **Jangan picu recomposition seluruh layar tiap detik:** `DisplayViewModel` memisahkan `clockState: StateFlow<DisplayClockState>` (`now`, `countdownSeconds`) dari `frame: StateFlow<DisplayFrame>`.
- `_frame` mempertahankan `now` dan `countdownSeconds` sebelumnya saat membandingkan perubahan struktural (`normalizedFrame != currentFrame`), sehingga `_frame` **hanya** memancarkan nilai baru ketika slide, jadwal, status prioritas, audio cue, atau data berubah.
- `clockStateFlow` hanya di-collect oleh composable daun (`HeaderClockBlock`, `CountdownText`, dan `LowPowerScreen`).
- Model display (`DisplayFrame`, `DisplayClockState`, `PrayerRow`, `AuxiliaryRow`, `OfficerRow`, `FridayDisplay`, `AnnouncementDisplay`) diberi anotasi `@Immutable`.

## 3. Animasi `RunningTextTicker` Ramah GPU
- `RunningTextTicker` di `DisplayScreen.kt` menggunakan `clipToBounds()` dan `graphicsLayer { translationX = ... }` tanpa `CompositingStrategy.Offscreen` maupun `BlendMode.DstIn` agar GPU TV tidak mengalokasikan *offscreen FBO* setiap frame (60fps).
- Pengukuran lebar teks (`textWidthPx`) dilakukan lewat `Modifier.onSizeChanged` pada teks, bukan dengan memutasi state di dalam blok `measure` `Layout`.

## 4. Inisialisasi Lazy `ExoPlayer` (`TvMediaController` & `MainActivity`)
- `TvMediaController` membuat instance `audioPlayer` dan `videoPlayer` secara **lazy** (hanya saat `playAudio(...)` atau `getOrCreateVideoPlayer()` / `playVideo(...)` dipanggil).
- `stopAudio()` dan `stopVideo()` langsung *no-op* jika player belum dibuat atau sedang idle.
- `MainActivity` hanya meminta `videoPlayer` saat slide media non-YouTube benar-benar aktif (`showVideo == true`).

## 5. Resolusi Decode Background (`DisplayBackgroundLayer`)
- `TARGET_MAX_EDGE` pada `DisplayBackgroundLayer.kt` dibatasi ke `1920` (1080p) untuk menekan pemakaian memori bitmap background di RAM TV yang terbatas.
