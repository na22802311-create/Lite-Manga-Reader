# point.md — catatan diskusi (untuk dilanjutkan di akun lain)

## Permintaan
Buat **Lite Manga Reader** (Android, Kotlin, Compose, Gradle, minSdk 24, offline total, tanpa akun/iklan/data pribadi).
Fitur: Library (grid/list, cover, folder, cari, sort, favorit, progres), Reader (5 mode, zoom, RTL/LTR, tema latar,
kecerahan, orientasi, keep-on), bookmark & riwayat, impor SAF, backup/restore, statistik, cache, tema, bahasa ID/EN.
Format: CBZ CBR CB7 CBT ZIP RAR 7Z PDF EPUB JPG PNG WEBP GIF BMP AVIF. Room + DataStore. GitHub Actions → APK artifact.
Preferensi pengguna: catat tiap poin diskusi di point.md, terutama sebelum limit token.

## Keputusan desain
- 1 modul `app`, DI manual (tanpa Hilt), tanpa Coil → APK kecil. Package: database, models, settings, library, reader, utils, ui/{screens,components,theme}.
- Reader: SINGLE/TWO_PAGE/VERTICAL = Pager; HORIZONTAL = LazyRow bebas; WEBTOON = LazyColumn. ZoomBox (pinch, double tap, pan; webtoon meneruskan pan-Y ke list).
- ZIP/7Z/EPUB akses acak via SeekableByteChannel; RAR (junrar) & TAR diekstrak ke cache/ext/<id> lalu dibaca per file; PDF via PdfRenderer; folder gambar via SAF.
- Bahasa: AppCompatDelegate.setApplicationLocales (AppCompatActivity). Tema: DataStore.
- Release APK: R8 + shrink, ditandatangani debug key. CI: `gradle` (setup-gradle 8.9), tanpa gradle-wrapper.jar.

## Batas jujur
RAR5 ditolak · GIF hanya frame pertama · AVIF hanya Android 12+ · EPUB teks murni ditolak · RAR/TAR: cover & jumlah halaman muncul setelah dibuka pertama kali · izin URI persisten terbatas (pakai Pindai folder).

## Status
- [x] Seluruh kode, resource (EN/ID), unit test, README, workflow ditulis.
- [ ] BELUM dikompilasi (sandbox tanpa akses Maven/Google). Langkah berikutnya: push ke GitHub → lihat Actions → perbaiki error kompilasi jika ada.
- Ide lanjutan: ikon launcher adaptif, region decoding untuk gambar sangat tinggi, detail manga/bab, keystore rilis.

## Update (iterasi 2)
- Bug: halaman webtoon (strip tinggi) tampil sempit di mode Single/Fit screen -> kini auto-deteksi strip panjang => mode Webtoon penuh lebar (`autoWebtoon`, default ON). Decoder untuk gambar sangat tinggi pakai RGB_565 + budget 2x agar lebar tidak diperkecil.
- Fitur: deteksi seri via nama folder (SeriesGroup/LibItem, SeriesScreen), judul dibersihkan dari suffix `_hash6`.
- Fitur: chapter berkelanjutan (siblings satu folder, natural order): tombol next/prev, tap maju di halaman terakhir, pill "Lanjut: ...".
- Repo GitHub: konektor hanya read (403 saat tulis); pengguna upload manual. File yang berubah dikirim sebagai zip patch.

## Update (iterasi 3)
- Default mode baca = Webtoon (pengguna lama perlu pilih sekali). Webtoon: tarik ke atas di akhir chapter -> otomatis buka chapter berikutnya (tombol "Lanjut" tetap ada).
- Konten 18+/NSFW: deteksi otomatis dari nama file/folder (library/Adult.kt, tanpa analisis gambar). Pengaturan "Tampilkan konten 18+" (default sembunyi) menyaring Beranda, Library, Riwayat, Favorit, Bookmark, statistik.
- Deteksi 18+ diperluas: ikut mengecek jalur file lengkap (nama folder situs sumber, mis. Doujindesu, NHentai, Manhwa18, Uncensored) dan kata doujin/hentai/uncensored tanpa batas kata.
- Deteksi 18+: nama situs dewasa dari daftar domain pengguna masuk ke regex (library/Adult.kt); daftar judul MangaDex dibaca offline dari assets/nsfw_titles.txt (isi dengan python tools/ambil_judul_nsfw.py dari root repo, lalu commit). Situs campuran (toomics, lezhin, webtoons dll) dan platform kreator sengaja TIDAK diblokir.

## Iterasi 4 - Tema (visual saja)
- Premium AMOLED Dark + Lavender Purple (Theme.kt), nav bawah floating pill, kartu/empty state/tab/pengaturan dirapikan, bar Reader senada.
- Tidak ada perubahan logika/fitur/izin/dependensi.

## Iterasi 6
- Chapter menyatu (iterasi 5) dibatalkan; kembali ke tarik ke bawah / tombol Lanjut untuk chapter berikutnya.
- Halaman webtoon tinggi dipotong jadi irisan (PageLoader.loadSlices) agar scroll halus.

## Iterasi 7
- Reader dikembalikan ke versi sesudah tema (sebelum chapter menyatu, irisan, prefetch, prioritas decode) karena scroll tersendat; sebelum update tema lancar.

## Iterasi 8
- Scroll tersendat saat membaca: filter 18+ dibangun ulang di thread utama tiap progres tersimpan. Sekarang combine(...).flowOn(Dispatchers.Default) di AppViewModel.

## Iterasi 9 - Rilis otomatis + update dalam aplikasi
- `release.yml`: push tag `vX.Y.Z` -> build, tanda tangan, verifikasi (apksigner + package + versi), GitHub Release + APK. Rilis ganda dicegah (jika sudah ada, hanya APK diganti).
- Versi dari tag: `versionName = X.Y.Z`, `versionCode = X*1_000_000 + Y*1_000 + Z` (selalu naik). applicationId tetap `com.litemanga.reader`.
- Signing hanya dari Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Tanpa itu release dihentikan (tidak pernah pakai kunci debug / kunci baru).
- Aplikasi: cek rilis terbaru saat dibuka (layar utama saja, bukan di Reader), dialog versi + changelog, unduh dengan progres, install lewat installer sistem. Tombol "Periksa pembaruan" ada di Pengaturan > Tentang.
- Izin baru: INTERNET dan REQUEST_INSTALL_PACKAGES (hanya untuk update).
- Cara rilis: buat tag, mis. `git tag v1.0.1 && git push origin v1.0.1` (atau Releases > Draft a new release > buat tag baru).

## Iterasi 10
- Catatan rilis otomatis dari daftar commit sejak tag sebelumnya (release.yml); Release buatan manual yang catatannya kosong ikut terisi.

## Iterasi 11
- tools/ambil_judul_nsfw.py: paginasi per jendela waktu (createdAtSince) karena MangaDex menolak offset >= 10000; sebelumnya workflow "Update NSFW titles" gagal di offset 10000.

## Iterasi 12
- Impor/scan folder: file yang sudah ada di library dilewati (dedupe berdasarkan authority + document id SAF, bukan string URI penuh), jadi folder yang sama dipilih ulang atau lewat induk berbeda tidak membuat entri ganda.
- Entri ganda lama tidak dihapus otomatis (agar riwayat baca aman); hapus manual.
- Test: DocKeyTest.

## Iterasi 13
- Release manual: Actions > Release > Run workflow, pilih patch/minor/major. Versi berikutnya dihitung dari tag terakhir; tag dibuat setelah build sukses. Push tag manual (vX.Y.Z) tetap berfungsi.

## Iterasi 14
- Pembaruan lewat browser: izin REQUEST_INSTALL_PACKAGES, FileProvider, dan kode unduh/pasang dalam aplikasi dihapus. Tombol "Update sekarang" membuka tautan APK Release di browser; pengecekan versi tetap otomatis.

## Iterasi 15
- Menu bawah dibuat seperti Lite Player: pil mengambang, tab aktif = pil gradien ungu dengan ikon + teks, tab lain ikon saja (lebar beranimasi).

## Iterasi 16
- Reader: status bar/tombol navigasi sistem kadang hilang saat bar pembaca tampil. Perintah show/hide diulang 300 ms kemudian dan diterapkan lagi saat jendela kembali fokus.

## Iterasi 17
- Reader: zoom tidak sengaja. Ketuk dua kali tidak lagi memperbesar 2,5x (dua ketukan cepat saat menampilkan bar memicunya); hanya mengembalikan ke ukuran normal saat sedang terzoom. Pinch tetap ada. Ketukan tunggal juga langsung (tanpa jeda deteksi ketuk ganda).

## Iterasi 18
- Pengaturan > Tentang: menampilkan versi aplikasi (dibaca dari versionName).

## Iterasi 19
- Pindah tab lambat: grouping+sorting daftar (buildItems, ~2000 komik) dijalankan di thread utama tiap tab Library dibuka. Sekarang di Dispatchers.Default dan hasil terakhir disimpan, jadi kembali ke tab langsung tampil.

## Iterasi 20
- Continuous Chapter Reading: switch di Pengaturan > Pengaturan pembaca (pref continuous, bawaan OFF). ON + mode vertikal/webtoon: chapter berikutnya ditambahkan di bawah saat mendekati akhir (4 item terakhir), dengan garis pemisah + judul, indikator memuat, dan pesan error + tombol Coba lagi (chapter di atas tetap terbaca). Tidak ada chapter ganda. Progres disimpan per chapter dan halaman; tombol prev/next mengikuti chapter yang sedang dibaca. OFF = perilaku lama (tombol Lanjut / tarik untuk chapter berikutnya).
- Belum dikompilasi/diuji di perangkat; mode halaman (horizontal/pager) tidak ikut digabung.

## Iterasi 21
- Continuous: ketukan di zona bawah tidak lagi membuka chapter berikutnya (atEnd selalu benar di chapter tambahan) -> loncat sendiri. Saat continuous ON, ketukan hanya menggulir.
- Slider halaman memakai chapter yang sedang dibaca (active), bukan chapter pertama; perintah GoIn menghitung indeks dari posisi chapter itu, jadi tidak lagi reset ke awal chapter pertama.

## Iterasi 22 — Custom Keybind (tombol volume)
- Menu baru "Keybind Settings" di Pengaturan: switch aktif/nonaktif, aksi Volume Atas, aksi Volume Bawah, tombol Reset ke default. Disimpan di DataStore (K.KEYBIND, K.VOL_UP, K.VOL_DOWN).
- Default: **OFF** setelah instal baru (dan update tidak pernah menyalakannya). Default aksi: Volume Atas = halaman berikutnya, Volume Bawah = halaman sebelumnya.
- Aksi: Next/Previous Page, Scroll Down/Up, Next/Previous Chapter, None (tombol tetap jadi volume normal).
- `KeyRouter` + `MainActivity.dispatchKeyEvent`: hanya VOLUME_UP/DOWN. Satu tekan = satu aksi (repeatCount > 0 diabaikan saat ditahan). Handler hanya terpasang saat keybind ON dan layar baca tampil, jadi di luar pembaca / saat OFF volume bekerja normal. Saat panel (pengaturan/bookmark) terbuka, volume normal.
- Berfungsi di mode vertikal/webtoon dan halaman (pager). Scroll = 0.4 tinggi layar; Next Page di mode vertikal = 0.85 tinggi layar (sama dengan ketuk).
- Belum dikompilasi/diuji di perangkat; cek build Actions dulu. Tes unit: KeybindTest.

## Iterasi 23 — Buka dari File Manager: chapter lain otomatis terbaca
- `LibraryRepository.addExternal`: setelah file dibuka dari File Manager, file komik lain di folder yang sama ditambahkan ke library dengan nama folder yang sama (entri ringan: jumlah halaman & cover muncul saat pertama dibuka). Navigasi Next/Previous Chapter yang sudah ada (siblings by folder, natural sort) dipakai apa adanya.
- Folder dibaca lewat: (1) izin folder persisten yang sudah dimiliki (hasil "Pindai folder"), atau (2) path file biasa bila app boleh membacanya. Tanpa keduanya hanya file yang dibuka yang masuk (batas Android, tidak bisa melihat isi folder tanpa izin).
- Path/URI file manager dipetakan ke docKey penyimpanan eksternal, jadi file yang sudah ada di library dari hasil scan dikenali (tidak dobel) dan memakai folder-nya.
- Hanya file komik (bukan gambar lepas), dan file `_tmp/.part` dilewati. Membuka Chapter 05 tetap mulai dari Chapter 05.
- `MangaDao.setFolder` baru (tanpa perubahan skema). Tes: `docIdFromFilePath`.

## Iterasi 24 — Buka foto dari File Manager: seluruh foto di folder tersambung
- Membuka satu gambar (JPG/PNG/WEBP/BMP/GIF/AVIF) dari File Manager membuka **seluruh folder** sebagai satu manga (format DIR), urut natural, dan mulai dari foto yang diketuk (`dao.saveProgress` ke indeks foto itu). Folder yang sama tidak dobel (dikenali lewat docKey, termasuk hasil Pindai folder).
- Syarat sama seperti chapter: butuh izin folder persisten (Pindai folder) atau path yang bisa dibaca. Tanpa itu hanya foto tunggal yang terbuka (perilaku lama).
- `Files.list` kini juga membaca folder `file://`.

## Iterasi 25 — Hapus seri dari library tidak lagi menutup aplikasi
- Penyebab dugaan: `removeSeries` menghapus chapter satu-satu (seri 600 chapter = 600 penghapusan, tiap kali seluruh library dihitung ulang) -> macet lalu aplikasi tertutup dan seri tidak hilang.
- Sekarang `LibraryRepository.removeAll(ids)`: satu kali baca, hapus DB per batch 400 (`MangaDao.deleteAll`), bersihkan cover/cache per file dengan `runCatching`; `AppViewModel.removeSeries` dibungkus `runCatching`. `remove(id)` memakai jalur yang sama.
- Belum dikompilasi/diuji di perangkat; penyebab pasti belum terkonfirmasi (tidak ada log crash).
