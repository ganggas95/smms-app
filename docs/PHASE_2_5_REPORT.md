# Laporan Phase 2.5 — Sinkronisasi Jadwal EQuran.id

**Tanggal:** 2026-12-05  
**Status:** Selesai (backend provider + API + WorkManager)  
**Acuan:** [Rencana pengembangan](SMMS_DEVELOPMENT_PLAN.md), [Catatan API EQuran](EQURAN_INTEGRATION.md), [Test plan](TEST_PLAN.md)  
**Device uji:** Emulator Android TV `Television_4K` (API 36), release APK ter-sign debug

## 1. Ruang lingkup yang diselesaikan

- Provider `EquranScheduleProvider` untuk tiga endpoint EQuran.id (provinsi, kabupaten/kota, jadwal bulanan) memakai Ktor client CIO + HTTPS.
- Validasi ketat: HTTP status, `code` internal, echo provinsi/kota/bulan/tahun, jumlah hari 28–31, tanggal unik, serta lima waktu shalat.
- Mapping timezone 34 provinsi → WIB/WITA/WIT dan penolakan jika tidak sama dengan profil masjid.
- Cache bulanan `sync_month_cache` selama 30 hari; refresh manual dapat memaksa.
- `EquranSyncService` untuk config, fetch/stage, preview, approve/reject, audit, dan status.
- Skema Room v3 + migrasi v2→v3 (`old_source` pada kandidat, tabel cache).
- Endpoint sync lengkap dengan sesi + CSRF.
- WorkManager periodic 24 jam (network constraint) hanya saat `autoSync=true`.
- Test provider/parser/timezone, API sync, migrasi, dan SyncEngine.
- Live smoke ke API asli dari emulator TV.

## 2. Skema v3

| Perubahan | Detail |
|---|---|
| `sync_candidates.old_source` | Membedakan `UPDATE` (lama SYNC) dan `CONFLICT` (lama MANUAL/CSV) |
| `sync_month_cache` | PK `(provider, province, kabkota, year_month)`, payload JSON, `fetched_at`, `expires_at` |
| Migrasi | `MIGRATION_2_3` ALTER + CREATE TABLE/INDEX; `MIGRATION_1_2` tetap |
| Test migrasi | v1→v3 dan v2→v3 lulus validasi Room |

## 3. Hasil pengujian

| Gate | Hasil |
|---|---|
| `:app:testDebugUnitTest` | **104 test, 0 failure** |
| `:app:connectedDebugAndroidTest` | **15 test, 0 failure** (migrasi 2 + repository 9 + sync 4) |
| `:app:lintDebug` | Lulus — 25 warning, 0 error |
| `:app:assembleDebug` | Lulus — 40 MB |
| `:app:assembleRelease` | Lulus — 3,5 MB, R8 aktif |

Cakupan test baru:

- `EquranProviderTest` (13): provinsi, kota, bulan 31 hari, 404, kode internal 500, echo bulan dinormalkan, hari kurang, waktu invalid, parse cache, JSON rusak, retry 5xx, mapping timezone 34 provinsi.
- `SyncRoutesTest` (5): status/proxy lokasi, config, fetch/preview, approve/reject, CSRF.
- `EquranSyncServiceTest` (4, instrumented): stage + approve 10 baris, konflik manual perlu konfirmasi, cache dan idempotensi, mismatch timezone.
- `MigrationTest` (2): v1→v3 dan v2→v3.
- Semua 86 test Phase 0–2 tetap lulus (total 104 unit).

## 4. Live smoke EQuran.id

Dijalankan pada release APK di emulator TV, kota **Kota Makassar / Sulawesi Selatan**, timezone
profil `Asia/Makassar`.

| Langkah | Hasil |
|---|---|
| `PUT /sync/config` + `acceptSource` | 200; timezone `Asia/Makassar`; status IDLE |
| `POST /sync/schedules` (`monthsAhead=1`, force) | 200; **310 kandidat NEW** (Des 2026 + Jan 2027) |
| Preview | 310 item, semuanya `NEW` |
| Approve semua | `applied=310, pending=0` |
| Jadwal Desember | 155 baris, semua `source=SYNC` |
| Jadwal Januari | 155 baris, `source=SYNC` |
| Re-fetch tanpa force | `usedCacheCount=2`, `newCount=0`, `pendingCount=0` |
| Konflik manual | Ubah Subuh 1 Des ke 04:50/MANUAL → fetch menghasilkan 1 `CONFLICT`; approve tanpa konfirmasi **409**, dengan konfirmasi **200** dan kembali 04:18/SYNC |
| Timezone mismatch | Pilih DKI Jakarta (WIB) → **422 TIMEZONE_MISMATCH**, config Makassar tidak berubah |
| WorkManager | Mengaktifkan `autoSync` menambahkan job `androidx.work` dengan latency ~24 jam dan constraint jaringan |

Respons status akhir:

```json
{
  "provider": "EQURAN",
  "enabled": true,
  "location": {
    "province": "Sulawesi Selatan",
    "kabkota": "Kota Makassar",
    "timezone": "Asia/Makassar"
  },
  "mosqueTimezone": "Asia/Makassar",
  "timezoneMatches": true,
  "autoSync": false,
  "autoApproveNew": false,
  "status": "IDLE",
  "pendingCount": 0,
  "attribution": "Sumber data: EQuran.id — Bimas Islam Kemenag"
}
```

## 5. Keputusan yang diterapkan

- Provider default tetap `NONE`; admin harus memilih lokasi dan menyetujui sumber.
- Data manual/CSV prioritas; auto-approve hanya baris baru, dan hanya jika diaktifkan.
- Konflik selalu butuh `confirmConflicts=true`; setiap apply menulis audit.
- Waktu diambil dari `tanggal_lengkap` + lima field waktu; `imsak/terbit/dhuha` diabaikan.
  **Catatan (SMMS 1.2.1):** ketiga waktu tersebut sekarang ikut disinkronkan melalui preview/approval.
- Cache 30 hari; fetch default bulan berjalan + berikutnya; maksimal 3 bulan.
- Tidak ada panggilan API langsung dari browser/TV; semua lewat server lokal.
- Atribusi EQuran.id/Bimas Islam Kemenag ditampilkan di status dan dokumentasi.

## 6. Keterbatasan

- Halaman dashboard `/sync` belum ada; konfigurasi/preview/approve masih via API (UI masuk Phase 4).
- Worker WorkManager belum dijalankan paksa pada perangkat; penjadwalan dan logika engine sudah teruji, worker hanya memanggil engine yang sama.
- Cakupan API live saat ini 34 provinsi dan 2026–2028; provinsi/tahun lain fallback manual.
- Tidak ada field timezone dari provider; mapping provinsi dapat berubah jika API menambah provinsi baru.
- Tidak ada SLA; kegagalan provider tidak mengubah jadwal lokal.
- APK release masih unsigned di workspace; smoke menggunakan salinan yang di-sign debug.
- Lint 25 warning: 20 peringatan versi dependency, 5 isu resource/manifest minor.

## 7. Artefak

| Artefak | Lokasi |
|---|---|
| Provider & DTO | `app/src/main/java/com/alhikmah/smms/sync/provider/equran/` |
| Sync engine | `app/src/main/java/com/alhikmah/smms/sync/EquranSyncService.kt` |
| WorkManager | `app/src/main/java/com/alhikmah/smms/sync/WorkManagerSyncScheduler.kt`, `sync/worker/` |
| Routes/DTO API | `app/src/main/java/com/alhikmah/smms/server/routes/SyncRoutes.kt`, `server/dto/SyncDtos.kt` |
| Catatan API | `docs/EQURAN_INTEGRATION.md` |
| Schema | `app/schemas/com.alhikmah.smms.data.db.AppDatabase/3.json` |
| Test | `app/src/test/.../sync/`, `app/src/androidTest/.../sync/` |

## 8. Langkah berikutnya

- **Phase 3 — TV Display**: hubungkan display ke timeline/priority/rotation dan tampilkan atribusi
  sumber saat data berasal dari sync.
- **Phase 4 — Dashboard**: halaman `/sync` dengan pemilih provinsi/kota, acknowledgement sumber,
  preview diff, approve/reject, status, dan tombol refresh.
- **Phase 5 — Reliability**: backup/restore, CSV import, hardening.
