# Menghubungkan Google Drive dan OneDrive

RayDrive memakai ID aplikasi milikmu sendiri, jadi tidak ada kunci rahasia di repo ini. ID cukup dibuat sekali, lalu ditempel di **Pengaturan > Google Drive dan OneDrive > Hubungkan**. ID dan token login disimpan terenkripsi di perangkat dan tidak ikut diekspor bersama pengaturan.

## Google Drive

1. Buka [Google Cloud Console](https://console.cloud.google.com/) dan buat project baru.
2. Cari **Google Drive API**, lalu tekan **Enable**.
3. Buka halaman **OAuth consent screen** (Google Auth Platform). Isi nama aplikasi dan emailmu, lalu pilih pengguna **External**.
4. Tambahkan akun Google-mu sebagai **Test user**.
5. Buka **Clients > Create client**, lalu pilih jenis **Desktop app**. Jenis ini dipakai untuk Android dan desktop.
6. Salin **Client ID** dan **Client secret** ke RayDrive.

Selama statusnya **Testing**, login Google berakhir setiap 7 hari dan kamu perlu login lagi. Untuk menghindarinya, ubah status menjadi **In production**. Google lalu menampilkan peringatan "aplikasi belum diverifikasi" saat login. Itu wajar untuk aplikasi buatan sendiri yang hanya kamu pakai.

## OneDrive

1. Buka [Microsoft Entra admin center](https://entra.microsoft.com/) dan masuk ke **App registrations > New registration**. Akun pribadi mungkin diminta membuat direktori atau akun Azure lebih dulu.
2. Pada jenis akun, pilih opsi yang mencakup **akun Microsoft pribadi**.
3. Pada Redirect URI, pilih **Mobile and desktop applications** (public client), lalu isi `http://localhost`.
4. Salin **Application (client) ID** ke RayDrive. OneDrive tidak memerlukan secret.

## Yang perlu diketahui

- **Kirim antar-drive:** file dialirkan langsung dari satu layanan ke layanan lain tanpa disimpan di perangkat, tetapi tetap memakai koneksi internetmu.
- **Impor ke RayDrive:** file melewati penyimpanan sementara, karena pustaka Telegram mengunggah dari file.
- **Cadangan kedua:** disimpan di folder `RayDrive`. File terenkripsi dan tersembunyi tidak ikut. Menghapus file di RayDrive tidak menghapus salinannya.
- **Dokumen Google:** Docs, Sheets, dan Slides disalin sebagai docx, xlsx, dan pptx.
