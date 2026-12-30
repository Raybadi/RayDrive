<a id="readme-top"></a>

<div align="center">

  <img src="assets/branding/raydrive-icon.webp" alt="RayDrive Logo" height="64" align="absmiddle" />
  <img src="assets/branding/raydrive-wordmark.webp" alt="RayDrive" width="210" align="absmiddle" />

  <h3>Cloud Storage Pribadi Berbasis Telegram API</h3>

  <p>
    Simpan, kelola, dan akses file pribadimu lintas perangkat dengan antarmuka bersih,<br />
    cepat, dan identitas visual khas <b>RayDrive</b>.
  </p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android%20%7C%20Desktop%20%7C%20Web-0EA5E9?style=for-the-badge" alt="Platform" />
    <img src="https://img.shields.io/badge/Build-Gradle%20Kotlin%20DSL-0F101A?style=for-the-badge&logo=gradle&logoColor=white" alt="Build" />
    <img src="https://img.shields.io/badge/Storage-Telegram%20API-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Storage" />
    <img src="https://img.shields.io/badge/Status-Active%20Development-F59E0B?style=for-the-badge" alt="Status" />
  </p>

  <p>
    <a href="#tentang-raydrive">Tentang</a> •
    <a href="#fitur-utama">Fitur</a> •
    <a href="#arsitektur">Arsitektur</a> •
    <a href="#mulai-cepat">Mulai Cepat</a> •
    <a href="#roadmap">Roadmap</a> •
    <a href="#kredit-dan-lisensi">Lisensi</a>
  </p>

</div>

---

## Tentang RayDrive

**RayDrive** adalah pengembangan kustom (hasil *fork* dari **Teledrive**) yang memanfaatkan Telegram sebagai media penyimpanan *cloud* pribadi. Repositori ini dirancang dengan struktur modular untuk mendukung pengalaman manajemen file lintas perangkat yang lebih ringan, konsisten, dan mudah dikembangkan.

> **Fokus utama:** menyederhanakan antarmuka *cloud drive*, merapikan arsitektur kode antar-platform, serta menghadirkan identitas visual baru untuk ekosistem **RayDrive**.

---

## Fitur Utama

<table>
  <tr>
    <td width="50%" valign="top">
      <b>☁️ Penyimpanan Berbasis Telegram</b><br /><br />
      Unggah, simpan, dan kelola berbagai jenis file langsung ke penyimpanan pribadi Telegram tanpa batas kapasitas lokal.
    </td>
    <td width="50%" valign="top">
      <b>🗂️ Manajemen File & Folder</b><br /><br />
      Atur koleksi dokumen, foto, dan arsip dalam struktur folder yang rapi layaknya layanan <i>cloud drive</i> modern.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>⚡ Streaming & Pratinjau Cepat</b><br /><br />
      Lihat dokumen atau putar file media secara langsung tanpa perlu menunggu seluruh file selesai diunduh.
    </td>
    <td width="50%" valign="top">
      <b>📱 Lintas Perangkat</b><br /><br />
      Arsitektur disiapkan untuk menjangkau Android, Desktop, dan tampilan web dalam satu repositori terpadu.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🎨 Branding Kustom RayDrive</b><br /><br />
      Mengusung ikon simbol dan <i>wordmark</i> khusus dengan palet biru langit dan aksen kuning keemasan yang bersih.
    </td>
    <td width="50%" valign="top">
      <b>🧩 Struktur Kode Modular</b><br /><br />
      Logika inti dan antarmuka dipisahkan ke dalam modul <code>shared</code> dan <code>ui</code> agar lebih mudah dirawat.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🔗 Google Drive & OneDrive</b><br /><br />
      Jelajahi, impor, kirim file antar-drive, dan simpan cadangan kedua. Lihat <a href="docs/CLOUD_SETUP.md">panduan menghubungkan</a>.
    </td>
    <td width="50%" valign="top">
      <b>📊 Analisis Penyimpanan</b><br /><br />
      Temukan file terbesar, ukuran tiap folder, dan file duplikat.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>✨ Raybot, Asisten AI</b><br /><br />
      Ngobrol, suruh merapikan, tanya isi dokumen, atau kirim foto, dengan API key sendiri. Lihat <a href="docs/AI_SETUP.md">panduan asisten</a>.
    </td>
    <td width="50%" valign="top">
      <b>🔎 Pencarian Pintar</b><br /><br />
      Ketik "foto bulan lalu di atas 10 MB". Paham tanggal, ukuran, jenis, tag, dan teks dalam foto (Android).
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🏷️ Tag, Versi & Ganti Nama Massal</b><br /><br />
      Beri tag warna, pulihkan versi lama, dan ganti nama banyak file sekaligus.
    </td>
    <td width="50%" valign="top">
      <b>🎵 Daftar Putar & Kenangan</b><br /><br />
      Putar audio berurutan dengan timer tidur, dan lihat foto dari tanggal yang sama di tahun lalu.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🪄 Aturan, Folder Pintar & Pengingat</b><br /><br />
      File baru tertata dan bertag sendiri, pencarian tersimpan tampil di Beranda, dan kamu diingatkan sebelum tanggal pada file jatuh tempo.
    </td>
    <td width="50%" valign="top">
      <b>✂️ Edit Foto & Alat PDF</b><br /><br />
      Potong, putar, coret, tutup, atau buramkan foto. Gabung, pisah, dan urutkan halaman PDF, atau ubah foto jadi PDF.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🗺️ Peta Foto</b><br /><br />
      Lihat foto di tempat ia diambil. Petanya dari OpenStreetMap, dan lokasi fotomu tetap di perangkat.
    </td>
    <td width="50%" valign="top">
      <b>🩺 Cek Cadangan</b><br /><br />
      Memastikan file benar-benar masih ada di Telegram dan mengunggah ulang yang hilang dari salinan di perangkat.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🌐 Tautan Berbagi</b><br /><br />
      Buat tautan publik lewat Google Drive atau OneDrive, dan tarik kembali kapan saja.
    </td>
    <td width="50%" valign="top">
      <b>📷 Khusus Android</b><br /><br />
      Pindai dokumen, widget, tombol cepat, dan buka file RayDrive dari aplikasi lain.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>💾 Data Aplikasi Ikut Aman</b><br /><br />
      Aturan, pengingat, folder pintar, daftar putar, tag, dan obrolan Raybot tersimpan di drive dan kembali saat ganti perangkat. API key tidak pernah ikut.
    </td>
    <td width="50%" valign="top">
      <b>🧹 Bersih-bersih Foto</b><br /><br />
      Temukan foto yang mirip, buram, atau screenshot lama, lalu pilih sendiri yang dihapus. Semua diperiksa di perangkat.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>📈 Laporan Bulanan</b><br /><br />
      File bertambah, ruang terpakai, dan yang belum dicadangkan, bulan demi bulan.
    </td>
    <td width="50%" valign="top">
      <b>⬇️ Simpan dari Tautan</b><br /><br />
      Tempel tautan unduhan, filenya langsung masuk ke drive.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🎙️ Rangkum Rekaman</b><br /><br />
      Raybot menulis isi rekaman lalu merangkumnya, dengan API key Gemini, OpenAI, atau OpenRouter. Isinya juga bisa dicari.
    </td>
    <td width="50%" valign="top">
      <b>📺 Putar ke TV & Kenali Isi Foto</b><br /><br />
      Di Android: tampilkan foto dan video di Chromecast, cari foto dengan kata seperti "kucing", dan pindai struk yang langsung diberi nama.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>👥 Drive & Album Bersama</b><br /><br />
      Undang orang dengan tautan atau QR, atur siapa yang boleh mengubah, atau bagikan beberapa file saja sebagai album. <a href="docs/SHARING.md">Cara kerja dan batasnya</a>.
    </td>
    <td width="50%" valign="top">
      <b>🔒 Folder Terkunci</b><br /><br />
      PIN atau sidik jari untuk folder tertentu di perangkat ini. Isinya hilang dari pencarian, galeri, dan Raybot. Ini kunci tampilan, bukan enkripsi.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🕘 Riwayat & File Sementara</b><br /><br />
      Lihat apa yang berubah dan urungkan. Atur file agar masuk sampah sendiri setelah waktunya.
    </td>
    <td width="50%" valign="top">
      <b>🖋️ Tanda Tangan, Sandi & Watermark</b><br /><br />
      Tanda tangani PDF, beri kata sandi, dan bubuhkan watermark pada foto atau PDF. Hasilnya selalu salinan baru.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>📡 Kirim lewat Wi-Fi</b><br /><br />
      Kirim atau terima file dengan perangkat lain di Wi-Fi yang sama, cukup lewat browser.
    </td>
    <td width="50%" valign="top">
      <b>🗜️ Ekstrak Arsip & Rekam Suara</b><br /><br />
      Buka ZIP, 7Z, RAR, dan TAR langsung ke folder drive, dan rekam suara tanpa pindah aplikasi.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🔁 Sinkron Folder (Desktop)</b><br /><br />
      Satu folder di komputer selalu sama dengan folder di drive, dua arah. Banyak penghapusan sekaligus menunggu izinmu. <a href="docs/SYNC_AND_PRIVACY.md">Cara kerjanya</a>.
    </td>
    <td width="50%" valign="top">
      <b>🐢 Batas Kecepatan & Jam Bebas</b><br /><br />
      Batasi unggahan dan unduhan, lalu bebaskan pada jam tertentu, misalnya tengah malam.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>⏰ Raybot Terjadwal</b><br /><br />
      Suruh sekali, dikerjakan rutin: "tiap Jumat, rapikan folder Unduhan". Raybot juga mengingat keinginanmu dan membuat tabel Excel atau dokumen Word.
    </td>
    <td width="50%" valign="top">
      <b>🙂 Orang di Foto</b><br /><br />
      Foto orang yang sama terkumpul sendiri. Mati secara bawaan, dan data wajah tidak pernah keluar dari perangkat.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>🖍️ Stabilo & Catatan PDF</b><br /><br />
      Geser di atas kata untuk menstabilo dan tempelkan catatan. Hasilnya terbaca di pembaca PDF mana pun.
    </td>
    <td width="50%" valign="top">
      <b>🎬 Potong Video, Kolase & Slideshow</b><br /><br />
      Ambil sebagian video atau suaranya tanpa menurunkan kualitas, gabung foto jadi kolase, dan putar slideshow bermusik.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <b>✅ Daftar Tugas</b><br /><br />
      Catatan dengan kotak centang dan pengingat, yang juga bisa diisi Raybot.
    </td>
    <td width="50%" valign="top">
      <b>💬 Komentar & Cadangan Kontak</b><br /><br />
      Bahas file di drive bersama, dan simpan kontak serta kalender HP ke drive (Android).
    </td>
  </tr>
</table>

---

## Arsitektur

Gambaran hubungan antar-modul di dalam repositori **RayDrive**:

```mermaid
flowchart LR
  subgraph Clients["Platform & Klien"]
    A["Android<br/>(android/)"]
    D["Desktop<br/>(desktop/)"]
    W["Website<br/>(website/)"]
  end

  subgraph Core["Modul Inti"]
    UI["Komponen UI<br/>(ui/)"]
    SH["Logika Bersama<br/>(shared/)"]
  end

  TG["Telegram API<br/>(Cloud Storage)"]

  A --> UI
  D --> UI
  A --> SH
  D --> SH
  UI --> SH
  W -.-> SH
  SH --> TG
```

| Modul | Peran | Status |
| :--- | :--- | :--- |
| `android/` | Aplikasi klien untuk perangkat Android | Dalam Pengembangan |
| `desktop/` | Aplikasi klien untuk perangkat Desktop | Dalam Pengembangan |
| `website/` | Halaman/antarmuka web proyek | Dalam Pengembangan |
| `shared/` | Logika bisnis dan integrasi bersama | Modul Inti |
| `ui/` | Komponen antarmuka yang dapat dipakai ulang | Modul Inti |
| `docs/` | Dokumentasi teknis dan catatan proyek | Tersedia |

---

## Struktur Repositori

<details>
<summary><b>📂 Klik untuk melihat daftar folder dan file utama</b></summary>

```text
RayDrive/
├── .github/                  # Konfigurasi & workflow GitHub
├── android/                  # Modul aplikasi Android
├── assets/
│   └── branding/             # Paket aset visual resmi RayDrive
│       ├── raydrive-app-icon.png
│       ├── raydrive-icon.webp
│       ├── raydrive-logo.svg
│       ├── raydrive-wordmark.webp
│       └── README.txt
├── desktop/                  # Modul aplikasi Desktop
├── docs/                     # Dokumentasi proyek
├── gradle/                   # Konfigurasi & wrapper Gradle
├── shared/                   # Kode dan logika bersama
├── ui/                       # Komponen antarmuka (UI)
├── website/                  # Modul halaman web
├── .gitignore
├── LICENSE
├── README.md
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
└── settings.gradle.kts
```

</details>

---

## Mulai Cepat

Pastikan kamu sudah memasang **Android Studio** atau **IntelliJ IDEA** beserta JDK yang kompatibel dengan konfigurasi Gradle proyek ini.

1. **Clone repositori**
   ```bash
   git clone [https://github.com/Raybadi/RayDrive.git](https://github.com/Raybadi/RayDrive.git)
   cd RayDrive
   ```

2. **Buka & sinkronkan proyek**
   Buka folder `RayDrive` melalui **Android Studio** atau **IntelliJ IDEA**, lalu tunggu proses *Gradle Sync* selesai.

3. **Verifikasi Gradle Wrapper (opsional)**
   * **Windows:**
```powershell
.\gradlew.bat --version
```
   * **macOS / Linux:**
```bash
./gradlew --version
```

4. **Jalankan modul target**
   * Pilih konfigurasi run untuk modul `android` guna menjalankan di emulator atau perangkat Android.
   * Gunakan task Gradle pada modul `desktop` untuk menjalankan versi Desktop.
   * Cek folder [`docs/`](./docs) untuk catatan tambahan konfigurasi proyek.

---

## Roadmap

- [x] Penerapan aset branding baru (**RayDrive** icon & wordmark)
- [x] Struktur proyek modular berbasis Gradle (Kotlin DSL)
- [x] Pembaruan tampilan halaman utama `README.md`
- [ ] Penyempurnaan tampilan antarmuka lintas platform
- [ ] Penambahan tangkapan layar aplikasi (*preview*) ke `README.md`
- [ ] Dokumentasi build & panduan penggunaan lengkap di `docs/`
- [ ] Rilis versi perdana untuk Android dan Desktop

---

## Aset Branding

<details>
<summary><b>🎨 Detail paket branding di <code>assets/branding/</code></b></summary>

| File | Kegunaan |
| :--- | :--- |
| `raydrive-logo.svg` | Logo vektor, tajam di semua ukuran |
| `raydrive-app-icon.png` | Ikon aplikasi untuk Windows, macOS, dan Linux |
| `raydrive-icon.webp` | Logo simbol untuk header |
| `raydrive-wordmark.webp` | Logo teks **RayDrive** untuk halaman *Tentang* dan materi visual |
| `README.txt` | Catatan penggunaan dan penerapan aset branding |

Semua ikon aplikasi, notifikasi, banner TV, dan ikon website dibuat dari satu gambar vektor lewat `.github/scripts/generate_brand_assets.py`.

</details>

---

## Kredit dan Lisensi

* Proyek ini merupakan *fork* dan pengembangan kustom dari [Teledrive](https://github.com/mgilangjanuar/teledrive).
* Dikelola dan dikustomisasi oleh **[Raybadi](https://github.com/Raybadi)**.
* Didistribusikan di bawah lisensi yang tercantum dalam file [LICENSE](./LICENSE).

<br />

<div align="center">
  <sub>Dibangun dengan ☕ dan kode modular oleh <b>Raybadi</b> • <a href="#readme-top">⬆️ Kembali ke atas</a></sub>
</div>
