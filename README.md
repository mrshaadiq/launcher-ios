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

**Tambahan dengan Shizuku (opsional)**

| Fitur | Tanpa Shizuku | Dengan Shizuku |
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
2. Nyalakan **Pusat kontrol Beranda** di setelan Aksesibilitas.
3. Beri akses notifikasi.

Kalau Android menolak langkah 2 atau 3 karena "setelan terbatas", buka info app Beranda, ketuk menu titik tiga, lalu pilih **Izinkan setelan terbatas**.

### Menambahkan Shizuku

1. Pasang [Shizuku](https://shizuku.rikka.app/) dan jalankan lewat debugging nirkabel.
2. Di Pengaturan Beranda, buka **Siapkan Beranda**, lalu ketuk **Ambil Alih Panel Bawaan** untuk memberi izin.
3. Barisnya berubah menjadi **Aktif** kalau panel bawaan sudah digantikan.

Shizuku perlu dijalankan lagi setelah HP restart kalau mulai otomatisnya tidak jalan. Selama Shizuku mati, Beranda tetap berfungsi seperti kolom "Tanpa Shizuku".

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
| Aksesibilitas | Menggambar di atas app lain, memotret layar untuk latar dan kartu, mengetahui app mana yang tampil. Isi layar tidak dibaca. |
| Akses notifikasi | Pusat notifikasi, banner, dan pemutar musik |
| Ubah setelan sistem | Kecerahan, rotasi, kunci otomatis |
| Jangan Ganggu | Saklar Jangan Ganggu |
| Bluetooth | Daftar perangkat |
| Shizuku | Fitur di tabel atas |

Potret layar hanya ada di memori. Catatan, susunan ikon, dan urutan app terbaru disimpan di HP.

## Keterbatasan

- Sebagian app bank menolak jalan saat debugging atau layanan aksesibilitas aktif. Ini aturan app-nya.
- Fitur Shizuku memakai fungsi internal Android, jadi pembaruan sistem bisa merusaknya.
- Status bar bawaan masih tampil di app lain.
- Papan PIN tetap milik sistem.
- Bagian Shizuku baru diuji di emulator (Android 17), belum di Infinix.

## Untuk pengembang

Kotlin dengan View biasa, tanpa Compose. Tes logika dijalankan dengan:

```
./gradlew testDebugUnitTest
```

| Bagian | File utama |
|---|---|
| Layar utama | `HomeActivity`, `HomeModel`, `HomeEdit`, `LaunchOverlay` |
| Layanan panel, gestur, dan kunci | `PanelService`, `PanelFrame`, `HomeGesture`, `LockView` |
| Pusat kontrol | `ControlPanel`, `Radio` |
| Notifikasi | `NotifService`, `NotificationList`, `Banner`, `NotificationDetail` |
| Pemindah app | `AppSwitcher`, `RecentApps` |
| Shizuku | `Kuasa` (di app), `KuasaService` (proses shell), `TakeoverFlags` (aturannya) |
| Kaca | `Glass`, `Blur`, `Wallpaper` |

Folder `debloat/` berisi skrip PowerShell untuk menonaktifkan app bawaan lewat adb dan mengaktifkannya lagi. Tidak ada yang dihapus, dan tanpa `-Jalankan` skripnya hanya menampilkan rencana.

## Mencopot

1. Pilih launcher lain di setelan aplikasi bawaan.
2. Matikan layanan aksesibilitas dan akses notifikasi Beranda.
3. Copot pemasangan. Catatan dan susunan ikon ikut terhapus.

## Lisensi pihak ketiga

- Font [Inter](https://rsms.me/inter/), SIL Open Font License 1.1.
- [Shizuku API](https://github.com/RikkaApps/Shizuku-API), lihat lisensinya di repo itu.
- AndroidX, Apache License 2.0.

Proyek ini tidak terkait dengan Apple. iOS adalah merek dagang milik pemiliknya.
