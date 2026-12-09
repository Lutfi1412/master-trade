lihat github saya yang ini https://github.com/Lutfi1412/simulasi-project.git dan refactori project ini ke kotlin multiplatform

ubah dalam bentuk android dan web pakai kotlin multiplatform ini

konsep nya sama yaitu simulasi trading, tapi ada beberapa revisi atau perbedaan dalam project nya

sebelumnya project menggunakan model yang sudah ada, sekarang project dilakukan manual atau kayak lagi pakai akun demo

tapi tetep pakai data realtime dari binance yaitu websocket nya, yang bener bener asli, diproject itu sudah ada ko pakai binance

simulasi ini hanya untuk solana

simulasi di lakukan manual entry nya

bisa banyak entry ga cuma 1 kali aja, jadi bener bener kayak simulasi bisa close/keluar dan entry/masuk, bisa tp/sl dengan input

untuk setiap card atau data ketika entry memuat detail card kayak setiap card di model

card nya: harga ketika masuk, harga saat ini (realtime), label long/shirt, btn close, btn sl/tp, waktu ketika masuk, trading sudah berapa menit, persentase berapa persen minus atau plus di posisi atau card ini, untung/rugi nya misal udah untung berapa atau rugi berapa, grafik untuk posisi ini jadi saya bisa tracking (di pukul berapa harga loss terparah atau profit besar/kayak aset saya sudah pernah di titik ini lo)

untuk grafik setiap (card/posisi) nya memuat(persentase, untung/rugi (rupiah), harga solana pada saat itu, jam atau pukul berapa) itu toltip ketika titiknya di klik, buat responsif di mobile atau pun di website, bisa di rengangin (kanan, kiri, atas, bawah) atau bisa interaksi user, mungkin x axis nya pakai pukul atau jam kelipatan 20 menit

sekarang konsep general atau uang atau saldo atau general keuntungan

nantinya saldo simulasi bisa di input mau berapa juga, ada keterangan sudah plusatau minus berapa contoh 1.000.000(+500.000)+100% gitu, tinggal di sesuaikan warna dan ukuran sesuai keadaan

terdapat grafik general juga untuk mengetahui pergeran uang, ini dalam bentuk jam aja dalam 2 hari terakhir

jika uang di update atau di input ulang, masuk ke history utama uang masuk/input misal 500.000, hasil akhir 200.000, untung/rugi, 300.000(-60%), grafik di mulai dari awal lagi

selanjutnya sistem ini on/off dan kalau di mobile berjalan di latar belakang jadi tetep berjalan aplikasi nya di background

jika aplikasi di pindah ke off atau server web/mobile tiba tiba mati, jika sedang ada posisi langsung close/keluar semua biar ga ambigu atau rancu

selanjutnya sistem entry kayak di binance aja terdapat biaya entry biaya close (peraturan binance(pakai nilai default saat ini dan beri kolom input jika sewaktu waktu biaya layanan berubah persentasenya)) bisa atur laverange, berapa biaya entry bisa persentase atau uang, short/long

untuk sistem ini punya data masing masing ya, jadi jika jalan di mobile dan di pc dia tuh data nya beda karna semua penyimpanan di lakukan di local masing masing, kayak punya akun yang berbeda saja

intinya konsep nya hampir sama dengan project github saya mungkin, terdapat fitur dan konsep yang beda yang sebelumnya automation sekarang manual, dan ada beberapa hal yang di tambah atau di kurang

nantinya cuma ada harga realtime solana di general

intinya fitur nya seperti itu ada beberapa yang saya tidak pakai kayak auto pakai model, auto keluar 8 jam, patokan dan sebagainya intinya konsep hampir sama cuma ada beberapa perubahan

project ini tidak perlu pakai server atau local atau mandiri dia bisa berjalan mandiri di masing masing device, tanpa bergantung satu sama lain

buat juga readme.md nya dari project yang kamu buat, dan bagaimana cara jalanin nya di web atau di mobile intinya readme buat yang lengkap

buat yang responsif dan bagus sekali tampilannya, jangan teralalu ai slop