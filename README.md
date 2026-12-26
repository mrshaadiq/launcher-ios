# Beranda

Launcher Android bergaya iOS. Dibuat untuk dipakai sendiri di Infinix Note 50 Pro (XOS), tapi dirancang untuk Android 12 ke atas.

Tanpa root, tanpa izin internet, dan tanpa ikon, font, atau aset Apple.

## Yang bisa dilakukan

**Layar utama**
- Grid ikon, dock, folder, pencarian, daftar semua app, dan widget (termasuk jam dan kalender buatan sendiri).
- App membesar dari ikonnya saat dibuka dan menyusut kembali ke ikonnya saat pulang.
- Kaca cair yang membiaskan latar di belakangnya.

**Panel**
- Pusat kontrol dari kanan atas, pusat notifikasi dari kiri atas. Panelnya mengikuti jari.
- Notifikasi bertumpuk per app. Unduhan menampilkan bilah kemajuan, panggilan menampilkan hitungan waktu.
- Tahan kartu notifikasi untuk membalas, memakai tombol dari app-nya, menunda (15 menit, 1 jam, 3 jam), atau menghapus.

**Pemindah app, layar kunci, dan app bawaan**
- Pemindah app dengan kartu bertumpuk.
- Layar kunci yang digambar di atas kunci asli. PIN dan sidik jari tetap milik Android.
- Catatan dan Pengaturan bergaya iOS.

**Dua cara menjalankan panel**

Panel, pemindah app, dan layar kunci butuh salah satu: Shizuku (Android 13 ke atas, disarankan) atau layanan aksesibilitas. Dengan Shizuku, aksesibilitas boleh dibiarkan mati, jadi app yang menolak layanan aksesibilitas tidak punya alasan itu lagi untuk menutup diri.

| Fitur | Aksesibilitas saja | Shizuku |
|---|---|---|
| Panel atas | Panel bawaan masih bisa ikut muncul | Hanya panel Beranda |
| Wi-Fi, Bluetooth, Mode Pesawat | Membuka setelan Android | Langsung berubah |
| Gestur bawah | Milik sistem, recents bawaan terlihat sebentar | Milik Beranda, kartunya mengikuti jari |
| Membuang kartu di pemindah app | Hanya hilang dari daftar | App-nya ikut ditutup |
| Banner notifikasi dan telepon masuk | Banner bawaan | Banner Beranda |

## Memasang

Belum ada APK siap unduh, jadi harus dibangun dulu. Yang dibutuhkan: Android Studio atau JDK 17 ke atas, dan Android SDK 36.

```
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Setelah terpasang, buka Beranda. Halaman **Siapkan Beranda** akan memandu tiga langkah:

1. Jadikan Beranda app layar utama.
2. Sambungkan Shizuku (langkahnya di bawah), atau nyalakan **Pusat kontrol Beranda** di setelan Aksesibilitas.
3. Beri akses notifikasi.

Kalau Android menolak langkah 2 atau 3 karena "setelan terbatas", buka info app Beranda, ketuk menu titik tiga, lalu pilih **Izinkan setelan terbatas**.

### Menambahkan Shizuku

1. Pasang [Shizuku](https://shizuku.rikka.app/) dan jalankan lewat debugging nirkabel.
2. Di Pengaturan Beranda, buka **Siapkan Beranda**, lalu ketuk **Panel lewat Shizuku** untuk memberi izin.
3. Barisnya berubah menjadi **Aktif** kalau sudah jalan.
4. Kalau **Pusat kontrol Beranda** pernah dinyalakan di Aksesibilitas, matikan. Selama menyala, Beranda memakai yang itu.

Shizuku perlu dijalankan lagi setelah HP restart kalau mulai otomatisnya tidak jalan. Selama Shizuku mati dan aksesibilitas tidak menyala, panel dan gestur bawaan HP yang dipakai; layar utama Beranda tetap jalan. Setelah Shizuku hidup lagi, cukup kembali ke layar utama.

## Gestur

| Gerakan | Hasil |
|---|---|
| Tarik dari kanan atas | Pusat kontrol |
| Tarik dari kiri atas | Pusat notifikasi |
| Usap ke atas dari tepi bawah | Pulang |
| Usap ke atas lalu tahan | Pemindah app |
| Geser garis bawah ke kanan (Shizuku) | App sebelumnya |
| Usap kartu ke atas | Tutup app |
| Tarik banner ke bawah, atau tahan | Balas, aksi, tunda |
| Usap banner ke atas | Singkirkan |

## Kapan bagian bawaan dikembalikan

Beranda tidak menghapus atau menonaktifkan paket sistem. Panel dan gestur bawaan hanya diminta berhenti selama Beranda bisa menggantikannya. Semuanya kembali sendiri saat:

- HP terkunci atau layarnya mati,
- layar mendatar,
- izin Beranda dicabut,
- Beranda atau Shizuku berhenti, termasuk karena crash.

Gestur bawah juga dikembalikan kalau Beranda bukan launcher utama, dan tidak pernah diambil di HP dengan navigasi tiga tombol.

## Izin dan privasi

App ini tidak punya izin internet, jadi tidak bisa mengirim apa pun.

| Izin | Dipakai untuk |
|---|---|
| Shizuku, atau Aksesibilitas | Menggambar di atas app lain, memotret layar untuk latar dan kartu, mengetahui app mana yang tampil. Isi layar tidak dibaca. |
| Akses notifikasi | Pusat notifikasi, banner, dan pemutar musik |
| Ubah setelan sistem | Kecerahan, rotasi, kunci otomatis |
| Jangan Ganggu | Saklar Jangan Ganggu |
| Bluetooth | Daftar perangkat |
| Shizuku saja | Mematikan panel bawaan, saklar langsung, menutup app, dan selama terkunci mendengarkan tombol daya supaya menu daya tetap bisa muncul. Di HP yang menahan sentuhan tepi bawah (XOS), layar sentuhnya dibaca langsung; hanya sentuhan yang mulai dari tepi bawah yang diteruskan ke Beranda, dan tidak ada yang disimpan |

Potret layar hanya ada di memori. Catatan, susunan ikon, dan urutan app terbaru disimpan di HP.

## Keterbatasan

- Sebagian app bank menolak jalan saat layanan aksesibilitas atau debugging aktif. Ini aturan app-nya. Dengan Shizuku, aksesibilitas tidak perlu menyala, tapi Shizuku sendiri memerlukan debugging.
- Mematikan debugging ikut mematikan Shizuku (dicek di emulator). Panel dan gestur bawaan langsung kembali, layar utama Beranda tetap jalan, dan Shizuku harus dinyalakan lagi sesudahnya. myBCA (dicoba 26 Desember 2026) terbuka sampai halaman masuk dengan debugging menyala dan panel Beranda aktif, dan pembayarannya berhasil dengan Beranda sebagai layar utama tanpa aksesibilitas Beranda.
- Fitur Shizuku memakai fungsi internal Android, jadi pembaruan sistem bisa merusaknya.
- Status bar bawaan masih tampil di app lain.
- Papan PIN tetap milik sistem.
- Bagian Shizuku diuji di emulator (Android 17) dan Infinix Note 50 Pro (XOS 16.3, Android 16). Telepon masuk, menu daya, dan alarm saat terkunci belum diuji di Infinix.
- Di Infinix, mengganti mode USB (misalnya menyalakan tethering atau transfer file) ikut mematikan Shizuku. Panel bawaan kembali sampai Shizuku dijalankan lagi.
- Di Infinix, kalau layar dinyalakan lagi kurang dari dua detik setelah dimatikan, kunci bawaan XOS terlihat sekitar satu detik sebelum kunci Beranda tampil.

## Untuk pengembang

Kotlin dengan View biasa, tanpa Compose. Tes logika dijalankan dengan:

```
./gradlew testDebugUnitTest
```

| Bagian | File utama |
|---|---|
| Layar utama | `HomeActivity`, `HomeModel`, `HomeEdit`, `LaunchOverlay` |
| Panel, gestur, dan kunci | `Panel`, `PanelFrame`, `HomeGesture`, `LockView` |
| Tempat panel berpijak | `Stand`, `KuasaStand` (Shizuku), `PanelService` (aksesibilitas) |
| Pusat kontrol | `ControlPanel`, `Radio` |
| Notifikasi | `NotifService`, `NotificationList`, `Banner`, `NotificationDetail` |
| Pemindah app | `AppSwitcher`, `RecentApps` |
| Shizuku | `Kuasa` (di app), `KuasaService`, `KuasaLayar`, dan `TouchReader` (proses shell), `TakeoverFlags` (aturannya) |
| Kaca | `Glass`, `Blur`, `Wallpaper` |

Folder `debloat/` berisi skrip PowerShell untuk menonaktifkan app bawaan lewat adb dan mengaktifkannya lagi. Tidak ada yang dihapus, dan tanpa `-Jalankan` skripnya hanya menampilkan rencana.

## Mencopot

1. Pilih launcher lain di setelan aplikasi bawaan.
2. Matikan akses notifikasi Beranda, dan layanan aksesibilitasnya kalau dipakai.
3. Copot pemasangan. Catatan dan susunan ikon ikut terhapus.

## Lisensi pihak ketiga

- Font [Inter](https://rsms.me/inter/), SIL Open Font License 1.1.
- [Shizuku API](https://github.com/RikkaApps/Shizuku-API), lihat lisensinya di repo itu.
- AndroidX, Apache License 2.0.

Proyek ini tidak terkait dengan Apple. iOS adalah merek dagang milik pemiliknya.
