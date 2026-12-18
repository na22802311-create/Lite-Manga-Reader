# Lite Manga Reader

Pembaca manga/manhwa/manhua/komik **lokal** untuk Android — ringan, minimalis, **sepenuhnya offline**.

- Kotlin · Jetpack Compose (Material 3) · Room · DataStore · Storage Access Framework
- Android 7.0+ (minSdk 24) · tanpa izin internet · tanpa akun · tanpa iklan · tanpa pengumpulan data
- `allowBackup=false`; semua data (metadata, progres, bookmark, cover) tersimpan lokal

## Format yang didukung (dan batasnya)

| Format | Library | Catatan jujur |
|---|---|---|
| CBZ, ZIP | commons-compress | akses acak, hemat RAM |
| CB7, 7Z | commons-compress + xz | arsip *solid* bisa lambat saat loncat halaman; terenkripsi tidak didukung |
| CBT, TAR | commons-compress | diekstrak ke cache disk saat pertama dibuka |
| CBR, RAR | junrar | diekstrak ke cache disk saat pertama dibuka. **Hanya RAR 1.x–4.x; RAR5 ditolak dengan pesan jelas** |
| PDF | `android.graphics.pdf.PdfRenderer` | dirender per halaman; PDF berpassword tidak didukung |
| EPUB | zip + parser spine | hanya EPUB berisi gambar (manga/komik); EPUB teks murni ditolak |
| JPG/JPEG, PNG, WEBP, BMP | `BitmapFactory` | — |
| GIF | `BitmapFactory` | hanya frame pertama (gambar diam) |
| AVIF | `BitmapFactory` | hanya **Android 12+ (API 31)**; di bawahnya file ditolak/halaman gagal dengan pesan |

Folder berisi gambar lepas juga dibaca sebagai satu manga (saat **Pindai folder**).
Format lain → pesan "tidak didukung".

## Seri, chapter, dan webtoon
- **Deteksi lewat nama folder:** saat *Pindai folder*, tiap sub-folder (mis. `Crimson Reset/`) dianggap satu **seri**; file `Chapter 01_a3d984.cbz` dst. menjadi chapter-nya. Di Library, folder berisi ≥2 chapter tampil sebagai satu kartu seri (tombol folder di header mengaktifkan/mematikan pengelompokan). Ketuk seri → daftar chapter + tombol *Lanjutkan*.
- Suffix hash downloader (`_a3d984`) disembunyikan di tampilan; file asli tidak diubah.
- **Lanjut otomatis ke chapter berikutnya:** di halaman terakhir muncul tombol *Berikutnya*; ketuk area "maju" sekali lagi di halaman terakhir juga pindah chapter. Bar bawah punya tombol chapter sebelumnya/berikutnya. Urutan chapter = natural sort nama (Chapter 2 < Chapter 10).
- **Webtoon otomatis:** bila halaman berupa strip panjang (lebar/tinggi < 0,5), chapter dibuka penuh lebar dalam mode Webtoon. Bisa dimatikan di pengaturan membaca.

## Cara kerja ringan
- Halaman didecode satu per satu dengan *sub-sampling* ke lebar layar; maksimal 2 decode paralel; cache bitmap dibatasi byte (≈ 1/6 heap); tetangga ±2 halaman diprefetch.
- RGB_565 otomatis di perangkat *low-RAM*.
- Cover: JPEG 360 px di `filesDir/covers`. Untuk RAR/TAR, cover & jumlah halaman muncul setelah file dibuka pertama kali.

## Batasan yang perlu diketahui
- Android membatasi izin URI persisten (±128 di Android ≤10, 512 di 11+). Untuk koleksi besar gunakan **Pindai folder** (satu izin untuk seluruh pohon), bukan memilih ratusan file satu per satu.
- Membuka file dari File Manager: bila izin persisten tidak diberikan, aplikasi menyimpan salinan pribadi (`filesDir/opened`). Hanya salinan itu yang dihapus saat dikeluarkan dari library.
- Double-tap-zoom membuat tap tunggal tertunda ±0,3 detik (perilaku standar Compose).
- Saat zoom aktif, geser tepi tidak pindah halaman; zoom keluar dulu.
- Backup/restore menyimpan progres, favorit, dan bookmark (bukan file manga); pencocokan lewat URI, lalu judul+ukuran.

## Build
GitHub Actions (`.github/workflows/build.yml`) berjalan di setiap push ke `main`:
unit test → `assembleDebug` + `assembleRelease` → artifact **LiteMangaReader-APK**.
APK release di-minify (R8) dan ditandatangani dengan debug key agar langsung bisa dipasang; ganti dengan keystore sendiri untuk rilis publik.

Lokal (JDK 17 + Android SDK 34):
```
gradle wrapper --gradle-version 8.9   # sekali saja, membuat gradlew
./gradlew testDebugUnitTest assembleRelease
```
APK: `app/build/outputs/apk/release/app-release.apk`

## Struktur
```
app/src/main/java/com/litemanga/reader/
  database/  Room: manga, bookmark
  models/    format, enum pengaturan
  settings/  DataStore + PrefsViewModel
  library/   impor, pindai folder, backup/restore
  reader/    sumber halaman per format, PageLoader, ReaderScreen, ZoomBox
  utils/     natural sort, SAF, cache, decoder
  ui/        AppViewModel, theme, screens/, components/
```

## Status pengujian
Unit test (`LogicTest`): natural sort, deteksi format, parser EPUB, resolusi path.
**Kode ini ditulis tanpa bisa dikompilasi di lingkungan penulis** (tidak ada akses Maven/Google). Build pertama di GitHub Actions adalah uji kompilasi pertama; bila gagal, lihat log dan perbaiki error kecil yang muncul.
