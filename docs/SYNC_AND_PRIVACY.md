# Sinkron folder, kecepatan, kontak, dan orang di foto

## Sinkron folder (desktop)

Buka **Pengaturan → Otomatis → Sinkron folder**, tekan **+**, lalu pilih satu folder di komputer dan satu folder di drive. Setelah itu keduanya dibuat selalu sama.

- File baru, perubahan, dan penghapusan dibawa ke dua arah selama RayDrive terbuka atau ada di baki sistem.
- File yang dihapus tidak langsung hilang. Di drive ia masuk **Sampah**, di komputer ia masuk folder tersembunyi `.raydrive-trash` selama 30 hari.
- Kalau banyak file hilang sekaligus (lebih dari 50, atau lebih dari 5 dan lebih dari seperempat isi folder), penghapusannya ditahan sampai kamu menjawab.
- Kalau file yang sama berubah di dua sisi, dua-duanya disimpan.
- Folder yang dipasangkan tidak boleh saling berisi, dan drive harus bisa kamu ubah.

## Batas kecepatan dan jam bebas

Atur di **Pengaturan → Cadangan → Kecepatan dan jam**. Pada **jam bebas** batasnya tidak berlaku, dan cadangan otomatis bisa disuruh menunggu sampai jam itu. Unggahan yang kamu mulai sendiri tidak menunggu.

Batas ini bekerja lewat perantara kecil di dalam aplikasi. Kalau kamu memakai proxy sendiri, proxy itu yang dipakai dan batas kecepatan tidak berlaku.

## Kontak dan kalender (Android)

Buka **Pengaturan → Otomatis → Kontak dan kalender**. RayDrive menyimpan kontak sebagai `Kontak.vcf` dan acara sebagai `Kalender.ics` di folder **Cadangan HP**. Versi lamanya tetap ada di riwayat file.

- Izinnya baru diminta saat kamu menyalakannya.
- Tidak disimpan ke drive bersama, karena semua anggota bisa membacanya.
- Memulihkan kontak membuka berkasnya di aplikasi Kontak. Memulihkan kalender hanya menambah acara yang belum ada.

## Orang di foto

Mati secara bawaan. Saat kamu menyalakannya di **Pengaturan → Otomatis → Orang di foto**, RayDrive mengunduh dua model pengenal wajah (sekitar 10 MB) satu kali, lalu memeriksa foto di latar belakang.

- Semua pengenalan terjadi di perangkat. Data wajah tidak diunggah, tidak ikut cadangan data aplikasi, dan tidak dikirim ke layanan AI.
- Foto tersembunyi dan isi folder terkunci tidak diperiksa.
- Mematikannya menghapus semua data wajah beserta modelnya.
- Pengelompokan bisa keliru. Keluarkan foto yang salah dari halaman orang itu, atau beri dua kelompok nama yang sama untuk menggabungkannya.

Model yang dipakai berasal dari [OpenCV Zoo](https://github.com/opencv/opencv_zoo): YuNet (lisensi MIT) dan SFace (lisensi Apache 2.0). Berkasnya diperiksa dengan SHA-256 setelah diunduh.
