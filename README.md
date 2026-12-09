# Tradingmaster

Simulator trading manual **SOLUSDT** untuk **Android dan web**, dibangun dengan Kotlin Multiplatform dan Compose Multiplatform. Harga berasal langsung dari WebSocket publik Binance USDⓈ-M Futures. Saldo, posisi, grafik, dan riwayat disimpan di perangkat masing-masing. Tidak ada backend aplikasi, akun exchange, API key, model prediksi, atau order uang sungguhan.

Refaktor konsep dari [Lutfi1412/simulasi-project](https://github.com/Lutfi1412/simulasi-project), referensi commit `7894313852faf9b4a4ef73995552c19c7c6504e8`. Model otomatis, patokan, BTC, dan timeout delapan jam diganti dengan terminal entry manual. Scaffold `server`, greeting, dan target Wasm dari template yang tidak dipakai sudah dibersihkan; aplikasi hanya membutuhkan target Android dan Kotlin/JS.

## Task 3 · modul Signal

Modul Signal memakai logika bersama Kotlin Multiplatform untuk Android dan web, dipindahkan dari [mining-trade](https://github.com/Lutfi1412/mining-trade) commit `ba374f276d4b2baf369d276487dfd0cd9d694ae0`. Home berisi simulasi; Signal berisi dashboard arus transaksi, log aktivitas, analisis, dan pengaturan. Android memakai bottom navigation, web memakai sidebar. Tombol ON/OFF global tetap terlihat pada navbar atas. ON mengikuti prasyarat simulasi: isi saldo dan tunggu harga SOL live. OFF menghentikan signal dan menutup posisi virtual. Signal tidak membuka posisi otomatis.

- Bawaan BTCUSDT dan SOLUSDT, masing-masing Future dan Trade/spot: delapan aturan BUY/SELL. Sumber dapat dipilih Binance langsung atau WebSocket server sendiri dengan format snapshot referensi. Binance memakai isi awal REST dan WebSocket, digabung dalam buffer terbaru dahulu; pembaruan signal paling sering setiap 200 ms.
- Dominasi berdasarkan **nilai USDT** BUY/(BUY+SELL), bukan jumlah transaksi. Bawaan minimum 88%, 15 pembaruan berbeda berturut-turut, cooldown 60 detik per simbol/pasar/sisi. Perubahan ambang mereset streak; reconnect memulai jendela baru agar data sebelum putus tidak ikut streak berikutnya.
- Pengaturan: minimum unggul 51–100%, streak 1–200, hingga enam simbol, limit transaksi 1–1000, pilihan pasar, URL server, kapasitas log 10–1.000.000 atau tanpa batas, serta leverage analisis 1–125x. Pengaturan dan log tersimpan bersama wallet lama; schema 1 tetap kompatibel. Mengganti saldo tidak menghapus signal.
- Log mempertahankan ambang saat signal, dominasi, BUY/SELL USDT, seluruh snapshot transaksi, ringkasan jendela dan VWAP. Detail penuh untuk 500 log terbaru; log lama diringkas dengan harga dan statistik tetap tersedia. Filter, penanda dibaca, hapus pilihan/semua, konfirmasi pengurangan kapasitas, dan unduh JSON/CSV tersedia. Android mengekspor melalui pemilih file sistem; browser mengunduh file lokal.
- Harga hasil signal dicatat pada +5m/+15m/+1h/+4h/+12h hanya ketika pemantauan aktif dan feed segar, toleransi terlambat maksimal lima menit. Harga yang terlewat saat OFF tidak diisi dengan harga rekayasa.
- Analisis memakai rumus referensi: bobot waktu separuh tiap 30 menit, skor 35% keseimbangan berbobot + 35% signal terbaru + 30% arah harga, dikurangi saat arah sering berganti. Termasuk grafik harga ketika signal, pengujian arah setelah 15/30 menit, kualitas sampel, serta skenario dan level ROI berbasis leverage. Skor adalah heuristik dan bukan probabilitas.
- **Perekaman/mining data per menit untuk pelatihan model tidak disertakan.** Foreground service Android menjalankan kedua modul selama sistem ON. Batasan browser di latar tetap berlaku; web tidak menyediakan service server yang berjalan saat tab ditutup.

Kode baru: `core/.../SignalEngine.kt`, `SignalFeed.kt`, `SignalEngineTest.kt`, serta `app/shared/.../SignalRuntime.kt` dan `SignalScreen.kt`. Tidak perlu menjalankan backend Node referensi. Salinan source referensi ada di `.reference/mining-trade/` dan tidak dipakai sebagai dependency aplikasi.

Verifikasi task 3: `:core:jvmTest`, `:app:androidApp:assembleDebug`, dan `:app:webApp:jsBrowserDevelopmentWebpack`. Pengujian browser mencakup isi saldo uji Rp1.000.000, ON global, keempat feed LIVE, signal nyata BTC/SOL, log dan detail snapshot, lalu OFF. Android APK berhasil dibangun; perilaku latar di perangkat fisik belum diuji karena tidak ada perangkat/emulator tersambung.

## Fitur simulasi

- Banyak posisi LONG / SHORT sekaligus, termasuk posisi berlawanan arah.
- Entry dalam dolar (USDT, ditampilkan sebagai $), dengan dasar **modal asli sebelum leverage** atau **nilai posisi sesudah leverage**; masing-masing mendukung nominal atau persentase saldo tersedia, leverage 1–125x.
- TP / SL opsional dalam **harga SOL** atau **persentase profit/rugi bersih (ROI)**, dapat diubah atau dihapus setelah entry.
- Close per posisi, close semua, atau OFF untuk menyelesaikan semua posisi.
- Card memuat harga masuk, harga terbaru, sisi, margin, leverage, kuantitas SOL, jam masuk, durasi menit, P&L dolar, ROI, biaya dolar, dan grafik posisi dalam dolar.
- Grafik posisi dengan titik inspeksi bercahaya dan tooltip waktu, harga SOL, P&L dolar, dan ROI. Ketuk / klik untuk memilih sampel; pinch untuk zoom, drag untuk geser. Tombol X±, Y±, pan empat arah, dan Reset juga tersedia untuk mouse maupun sentuhan.
- Grafik ekuitas untuk 48 jam terakhir, dengan sumbu waktu kelipatan 20 menit (interval diperbesar ketika rentangnya panjang).
- Saldo awal diisi dalam Rupiah dengan pemisah ribuan otomatis (`1000000` tampil `1.000.000`) dan preview dolar. General menampilkan saldo dan hasil dalam Rupiah beserta nilai dolar kecil. Mengganti saldo menutup posisi, mengarsipkan input / hasil akhir / untung-rugi / grafik / jurnal posisi, lalu memulai sesi baru dalam kondisi OFF.
- Entry fee dan close fee dapat diedit. Posisi menyimpan kurs dan persentase close fee saat dibuka.
- Form entry berupa modal dialog dengan preview modal terkunci, notional, fee entry, total alokasi, dan sisa dana. Tema gelap dengan aksen pasir, angka monospace, dan indikator profit / loss. Layout dua kolom di layar lebar dan satu kolom di ponsel.
- Android foreground service dengan notifikasi dan tombol OFF agar pemantauan berjalan saat activity berada di latar belakang.
- Pemulihan sesi setelah crash / reload; proteksi penulisan wallet oleh beberapa tab pada origin browser yang sama.

## Persiapan

Gunakan JDK 21 dan Android SDK yang sesuai katalog versi proyek. Versi build saat implementasi:

| Komponen | Versi |
| --- | --- |
| Gradle wrapper | 9.9.3 |
| Kotlin | 2.4.21 |
| Android Gradle Plugin | 9.3.1 |
| Compose Multiplatform | 1.13.0 |
| Ktor client | 3.6.2 |
| Android minimum | API 28 / Android 9 |
| Android compile | API 37 minor 1 |
| Android target | API 37 |

Android Studio: buka folder root, gunakan Gradle JDK 21, tunggu Gradle sync, lalu instal SDK yang diminta melalui SDK Manager. `local.properties` berisi `sdk.dir` di mesin Anda dan tidak untuk dibagikan. Gradle mengunduh Node / Yarn untuk target web; instalasi Node global tidak wajib.

Koneksi internet diperlukan saat mengunduh dependency dan menerima harga Binance. Browser modern dengan WebAssembly untuk renderer Skia dan **Web Locks API** diperlukan. Jalankan web di `localhost` atau HTTPS; origin HTTP non-localhost tidak menyediakan Web Locks di sebagian browser.

## Menjalankan web

Dari root proyek pada PowerShell:

```powershell
.\gradlew.bat :app:webApp:jsBrowserDevelopmentRun --console=plain
```

Buka URL lokal yang dicetak webpack, biasanya `http://localhost:8080`. Hentikan dengan Ctrl+C. Server tersebut hanya menyajikan asset web saat pengembangan; tidak menjalankan logika trading atau menyimpan akun. Semua simulasi berjalan dalam tab browser.

Di macOS / Linux gunakan `./gradlew` sebagai pengganti `.\gradlew.bat`.

Build web untuk distribusi:

```powershell
.\gradlew.bat :app:webApp:jsBrowserDistribution --console=plain
```

Hasil ada di `app/webApp/build/dist/js/productionExecutable/`. Sajikan seluruh isi folder tersebut melalui static hosting HTTPS. File renderer `.wasm` harus ikut dan sebaiknya disajikan dengan MIME `application/wasm`. Jangan membuka `index.html` dengan `file://`. Hosting statis hanya menyajikan file; tidak diperlukan backend / database / VPS khusus. Kompilasi target web menggunakan Kotlin/JS; ini tetap target Kotlin Multiplatform, dengan UI Compose yang sama seperti Android.

## Menjalankan Android

1. Pilih konfigurasi `app.androidApp` di Android Studio.
2. Pilih emulator atau perangkat Android API 28 ke atas.
3. Tekan Run. Izinkan notifikasi agar status layanan mudah dipantau.
4. Isi saldo, tunggu feed LIVE, lalu nyalakan simulasi dari activity.

Build APK debug lewat terminal:

```powershell
.\gradlew.bat :app:androidApp:assembleDebug --console=plain
```

APK: `app/androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

Jika perangkat sudah tersambung dan USB debugging aktif:

```powershell
.\gradlew.bat :app:androidApp:installDebug
```

Service aktif saat simulasi ON; notifikasi menyediakan **Matikan & close semua**. Menekan Home atau memindahkan activity ke latar tidak mematikan simulasi. Menghapus activity dari recent apps biasanya mempertahankan service, tetapi perilaku OEM bisa berbeda. Service memakai `START_STICKY`: ketika Android menjalankannya kembali setelah proses dihentikan sistem, storage diinisialisasi tanpa activity, posisi lama direkonsiliasi menggunakan snapshot terakhir, lalu pemantauan dilanjutkan setelah feed segar. OFF eksplisit membatalkan pemulihan. Restart tetap bergantung pada Android/vendor; force-stop dan reboot tidak memulai service otomatis.

Untuk durasi panjang, pilih penggunaan baterai **Tidak dibatasi / Unrestricted**, izinkan aktivitas latar dan autostart jika tersedia, dan matikan **Jeda aktivitas aplikasi jika tak dipakai**. Pengaturan terakhir benar untuk kebutuhan ini, tetapi bukan pengganti pengecualian optimasi baterai/Doze. Izinkan notifikasi untuk memantau service. Uji di HP: ON → Home → layar mati setidaknya 60–90 menit → periksa feed/signal terbaru; putuskan internet sebentar lalu sambungkan lagi untuk memastikan sistem tetap ON dan feed pulih. Pengujian perangkat fisik diperlukan karena pembatasan vendor berbeda-beda.

Service memakai tipe `specialUse` karena tugasnya pemantauan simulasi lokal yang dimulai pengguna. Jika kelak dipublikasikan di Play Store, deklarasi tipe service ini perlu disertakan dalam proses peninjauan toko. Wake lock digunakan hanya selama service hidup.

## Cara memakai

1. **Isi saldo** misalnya ketik `35000`: field menampilkan **35.000** dan konversi kecil **≈ $2,19** pada kurs Rp16.000/USDT. Nilai Rupiah mendukung paste angka bertitik dan desimal koma; kurs Rupiah di pengaturan memakai format yang sama.
2. Di **Pengaturan biaya**, sesuaikan kurs Rupiah per USDT dan biaya entry / close. Kurs awal `16000` adalah kurs simulasi manual. General menampilkan saldo, hasil profit/rugi, dan dana tersedia dalam Rupiah + dolar.
3. Tunggu harga LIVE dan tekan **Nyalakan simulasi**.
4. Klik **+ Buka entry** untuk membuka modal dialog. Pilih LONG / SHORT, dasar nominal, nominal atau persen, dan leverage.
5. **Modal asli** berarti collateral sebelum leverage. Misalnya $10 pada 5x menghasilkan nilai posisi $50; fee entry 0,05% dari $50 = $0,025, sehingga dana dialokasikan $10,025. **Nilai posisi** berarti notional sesudah leverage: input $50 pada 5x juga mengunci modal $10. Keduanya tidak mengharuskan pengguna menghitung konversi sendiri.
6. Dalam mode **% saldo tersedia**, persentase mengacu saldo tersedia saat ini, setelah modal posisi sebelumnya dan fee dipotong. Pada saldo tersedia $100 dan 5x, input 20% dengan dasar modal asli mengunci $20 (nilai posisi $100); dengan dasar nilai posisi menghasilkan notional $20 (modal $4). Fee entry tetap terpisah. Input 100% modal dapat melebihi saldo karena fee; tombol **Gunakan maksimum** menghitung nominal maksimum setelah menyisihkan fee.
7. Preview menampilkan modal terkunci, nilai posisi, fee, total dialokasikan, serta sisa dana yang dapat dipertaruhkan. Preview diperbarui dengan saldo terbaru; perhitungan saat submit memakai ledger terbaru juga.
8. Pilih **Harga SOL** untuk TP/SL dalam USDT per SOL, atau **Profit / rugi %**. Dalam mode persen, isi angka positif: profit 20 berarti target **+20% ROI bersih**, rugi 10 berarti batas **−10% ROI bersih**. ROI mengacu modal + entry fee, setelah estimasi close fee. Jadi ini bukan persentase perubahan harga SOL. Batas rugi harus lebih dari 0 dan kurang dari 100%.
9. Target persen dikonversi menjadi harga SOL tetap saat entry atau perubahan TP/SL, memakai leverage dan biaya posisi tersebut. Kartu posisi memperlihatkan harga target dan ROI-nya. Harga yang sudah terlewati akan ditolak; batas rugi yang lebih kecil dari biaya dua sisi juga dapat sudah terlewati saat entry. Berpindah mode harga/persen mengosongkan kedua field untuk mencegah angka diterapkan dalam satuan yang salah.
10. Pantau setiap kartu dan grafik. Posisi, riwayat trading, fee, seluruh grafik, dan tooltip menggunakan dolar. Marker bercahaya menunjukkan titik yang bisa diperiksa; zoom memperlihatkan lebih banyak titik pada data padat.
11. **Matikan & tutup posisi** menutup semua dan mengubah sistem ke OFF. Harga publik tetap ditampilkan ketika OFF.
12. **Ganti saldo** memulai sesi baru. **Riwayat saldo** mempertahankan input, hasil akhir, dan untung/rugi dalam Rupiah; jurnal trading yang dibuka di dalam arsip tetap dolar.

Input dolar dan persen menerima titik atau koma sebagai desimal, tanpa pemisah ribuan. Tampilan angka menggunakan format Indonesia: titik untuk ribuan dan koma untuk desimal. Simbol $ mengacu USDT (≈ USD), bukan feed kurs USD terpisah. Seluruh P&L sudah memperhitungkan entry fee dan estimasi close fee; close akhir memakai harga tick terakhir saat dieksekusi.

## Perhitungan ledger

Ledger lokal tetap memakai IDR agar data sesi lama kompatibel, sedangkan form dan tampilan trading memakai dolar. Harga feed memakai USDT per SOL. Setiap posisi membekukan kurs pada entry sehingga mengubah kurs tidak mengubah hasil posisi lama.

```text
notional IDR = margin × leverage
quantity SOL = notional IDR / kurs / harga entry
entry fee = notional IDR × entry fee % / 100
close fee = harga terbaru × quantity SOL × kurs × close fee % / 100
gross LONG = (harga terbaru − harga entry) × quantity SOL × kurs
gross SHORT = (harga entry − harga terbaru) × quantity SOL × kurs
settlement = max(−margin, gross − close fee)
P&L net posisi = settlement − entry fee
ROI posisi = P&L net / (margin + entry fee) × 100
saldo terealisasi = saldo awal − semua entry fee + settlement posisi tertutup
tersedia = saldo terealisasi − margin posisi terbuka
ekuitas = saldo terealisasi + settlement posisi terbuka
hasil sesi = ekuitas − saldo awal
hasil sesi % = hasil sesi / saldo awal × 100
```

Contoh: saldo Rp1.000.000, LONG margin Rp100.000, 10x, entry SOL 100 USDT, kurs Rp16.000, biaya dua sisi 0,05%. Entry fee Rp500; ketika SOL 110, gross Rp100.000 dan close fee Rp550. Hasil net posisi Rp98.950, saldo akhir Rp1.098.950.

Tampilan dolar posisi diperoleh dari nilai ledger dibagi kurs yang dibekukan pada entry. General memakai kurs pengaturan saat ini untuk konversi kecil. Arsip sesi baru menyimpan kurs saat pengarsipan agar grafik dolarnya tetap konsisten. Arsip lama yang belum menyimpan kurs memakai kurs pengaturan saat ditampilkan. Tidak ada konversi ulang / penghapusan wallet lama.

Model memakai **isolated margin sederhana**: ketika gross dikurangi estimasi close fee mencapai minus margin, posisi ditutup dengan alasan `MARGIN HABIS`. Kerugian settlement dibatasi sebesar margin; entry fee tetap terpakai. Ini bukan replikasi mesin likuidasi Binance: maintenance margin tier, funding, slippage, order book, mark-price liquidation, dan diskon VIP / BNB belum dimodelkan. TP / SL dieksekusi pada **harga tick yang diamati**, sehingga lompatan harga dapat menghasilkan eksekusi melewati level input.

Default taker 0,05% untuk entry dan close mengacu pada [penjelasan biaya resmi Binance](https://www.binance.com/en/support/faq/detail/360033544231), diperiksa 8 Desember 2026. Entry simulator adalah eksekusi segera / market, sehingga memakai tarif taker. Maker reguler 0,02% tidak menjadi default; pengguna dapat mengubah kolom biaya sesuai asumsi yang diinginkan.

## Feed dan kondisi terputus

Endpoint langsung dari perangkat:

```text
wss://fstream.binance.com/market/ws/solusdt@aggTrade
```

Stream `aggTrade` memberikan harga transaksi Futures SOLUSDT; bukan spot atau mark price. Referensi: [Binance WebSocket market streams](https://developers.binance.com/en/docs/catalog/core-trading-derivatives-trading-usd-s-m-futures/api/ws-streams/market). Tidak ada harga acak / fallback palsu. Jika jaringan / wilayah memblokir Binance, status menunjukkan kegagalan dan entry tidak diizinkan. Jam perangkat harus benar; pesan yang terlalu lama ditolak.

- Feed reconnect otomatis dengan jeda 1–30 detik.
- Harga dianggap kedaluwarsa setelah 15 detik tanpa tick valid. Posisi ditutup menggunakan harga valid terakhir; alasannya dicatat. Sistem, service, dan pemantauan signal tetap ON untuk mencoba kembali. Entry baru ditolak selama harga belum segar.
- Setelah koneksi pulih, feed dan signal melanjutkan otomatis. Posisi yang ditutup tidak dibuka kembali; tidak ada entry otomatis.
- Web: `pagehide` menutup posisi dan menyimpan saldo saat tab ditutup / navigasi normal. Timer / socket browser dapat ditangguhkan ketika tab di latar; web tidak menjanjikan eksekusi latar seperti aplikasi native. Jeda feed yang terdeteksi diselesaikan dengan snapshot terakhir.
- **Proses / perangkat mati mendadak tidak dapat menjalankan kode penutupan pada saat mati.** Snapshot disimpan setiap 5 detik, setelah perubahan pengguna, dan segera ketika TP / SL menutup posisi. Saat runtime dimuat ulang, semua posisi yang masih terbuka di snapshot ditutup dengan harga snapshot, alasan `PEMULIHAN · HARGA TERAKHIR`. Android melanjutkan pemantauan bila service aktif dijalankan ulang oleh sistem; membuka aplikasi biasa setelah force-stop/reboot tetap OFF. Ini adalah kebijakan rekonsiliasi simulasi, bukan bukti harga pasar saat perangkat mati. Snapshot terakhir dapat tertinggal sampai sekitar 5 detik.

## Penyimpanan dan grafik

- Android: SharedPreferences privat `tradingmaster`, key `ledger-v1`. Backup Android dimatikan agar data tidak otomatis disalin lintas perangkat.
- Web: localStorage key `tradingmaster-ledger-v1`, terpisah per browser / profil / origin. Port atau domain berbeda berarti wallet berbeda. Mode privat / penghapusan site data menghapus data tersebut.
- Browser mengambil exclusive Web Lock `tradingmaster-wallet-v1`. Tab kedua tidak diizinkan menjalankan wallet yang sama. Tutup tab pemilik lalu muat ulang tab kedua. Lock dilepas browser ketika proses mati; tanpa ketergantungan timer lease.
- Data diserialisasi JSON dengan schema versi 1. Data yang gagal dibaca tidak ditimpa; aplikasi menampilkan kegagalan.
- Kegagalan tulis / quota menghentikan simulasi dan menampilkan pesan. Sesi tersimpan sebelumnya dipertahankan. Riwayat lokal memakai kapasitas perangkat / browser; tidak ada penyimpanan cloud.
- Ekuitas direkam berkala setiap 20 detik serta pada transaksi, dengan jendela 48 jam. Grafik tidak mengarang tick untuk interval ketika aplikasi tidak berjalan.
- Posisi merekam sampel setiap 20 detik, setiap rekor profit / loss baru, dan saat close. Setelah 20.000 titik, bagian lama dipadatkan sambil mempertahankan extrema dan titik awal. Grafik adalah jejak sampel, bukan rekaman setiap transaksi Binance.
- Riwayat saldo menyimpan grafik ekuitas 48 jam terakhir sesi tersebut dan seluruh jurnal posisinya. Arsip dapat membesar seiring penggunaan; jangan hapus data aplikasi jika ingin mempertahankannya.
- UI diperbarui maksimal sekitar empat kali per detik; pengecekan level TP / SL tetap dilakukan pada setiap tick valid yang diterima.

## Struktur kode

```text
core/
  src/commonMain/.../TradingEngine.kt       ledger, kalkulasi, TP/SL, arsip
  src/commonMain/.../OrderInput.kt          sizing dolar/persen, target ROI, format Rupiah
  src/commonTest/.../                       pengujian ledger dan input order
app/shared/
  src/commonMain/.../App.kt                 dashboard, saldo dan jurnal
  src/commonMain/.../EntryDialog.kt         modal entry dan TP/SL dua mode
  src/commonMain/.../MoneyInput.kt          format Rupiah dan pemetaan kursor
  src/commonMain/.../TradingChart.kt        grafik Compose interaktif
  src/commonMain/.../TradingRuntime.kt      feed, reconnect, persist, pemulihan
  src/androidMain/.../TradingPlatform.*     storage / clock / Ktor OkHttp
  src/jsMain/.../TradingPlatform.*          localStorage / Web Locks / Ktor JS
app/androidApp/                             activity, service, manifest
app/webApp/                                 entrypoint browser dan asset statis
Task/task1.md                              spesifikasi awal
```

## Verifikasi

```powershell
.\gradlew.bat :core:jvmTest :app:androidApp:assembleDebug :app:webApp:jsBrowserDevelopmentWebpack --console=plain
```

Tes ledger mencakup fee dan konservasi saldo, long / short bersamaan, kedua arah TP / SL, gap harga, isolated margin, reset / arsip, serialisasi / pemulihan, validasi order, pembekuan kurs / biaya, OFF, serta retensi ekuitas. Tes tambahan memeriksa kesetaraan modal / notional, persentase dari saldo tersisa, maksimum sesudah fee, konversi ROI long/short dengan fee asimetris, trigger TP/SL persen, format Rupiah, serta pembacaan arsip lama. Test report: `core/build/reports/tests/jvmTest/index.html`.

Untuk memastikan alur di perangkat, coba isi saldo → ON → dua entry → ubah TP / SL → close → OFF → ganti saldo → buka arsip; lalu tutup aplikasi paksa saat posisi terbuka dan cek alasan pemulihan saat dibuka ulang. Perilaku baterai latar tetap perlu diperiksa pada ponsel yang akan digunakan karena tiap vendor dapat membatasi service.

## Referensi merah di Android Studio walaupun build berhasil

Setelah perubahan dependency atau target Kotlin Multiplatform, jalankan **File → Sync Project with Gradle Files**. Build terminal tidak otomatis mengimpor ulang model dependency ke editor. Tunggu Gradle sync dan indexing selesai sebelum menilai error `Unresolved reference`.

Dependency Ktor client, coroutines, dan serialization dideklarasikan secara eksplisit melalui `gradle/libs.versions.toml`. Ktor core memakai `api` karena tipe `HttpClient` muncul pada API publik platform. Engine OkHttp khusus Android; engine JS khusus browser. Tidak perlu menambahkan Ktor server ke aplikasi ini.

Untuk menyiapkan dependency metadata yang dipakai impor IDE dan memeriksa kode common:

```powershell
.\gradlew.bat prepareKotlinIdeaImport :core:compileCommonMainKotlinMetadata :app:shared:compileCommonMainKotlinMetadata
```

Setelah perintah selesai, tetap lakukan Sync di Android Studio agar editor memakai model terbaru. Folder `build/ide-cleanup-backup/` menyimpan backup scaffold lama yang dibersihkan; folder ini bukan source aplikasi.
