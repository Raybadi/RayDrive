# Memakai Raybot, asisten AI

Raybot memakai API key milikmu sendiri, jadi tidak ada kunci rahasia di repo ini. Kuncinya disimpan terenkripsi di perangkat, tidak ikut diekspor bersama pengaturan, dan terhapus saat kamu keluar dari akun. Biaya pemakaian ditagih oleh layanan AI yang kamu pilih.

## Memasang API key

1. Buka **Pengaturan > Asisten AI > Layanan AI**, lalu pilih layanan.
2. Tekan **Ambil API key** dan buat kunci di situs layanan itu.
3. Tempel kuncinya, tekan **Periksa API key**, lalu pilih model. Model kecil biasanya lebih murah. Pilih yang mendukung alat (*tools* atau *function calling*).

| Layanan | Tempat membuat kunci |
| :--- | :--- |
| Claude (Anthropic) | https://platform.claude.com/settings/keys |
| Gemini (Google) | https://aistudio.google.com/apikey |
| OpenAI | https://platform.openai.com/api-keys |
| OpenRouter | https://openrouter.ai/settings/keys |
| Layanan lain | Alamat apa pun yang kompatibel dengan OpenAI, misalnya server di jaringan sendiri |

Alamat harus memakai `https`. Alamat `http` hanya diterima untuk perangkat sendiri dan jaringan lokal.

Kamu bisa menyimpan beberapa layanan sekaligus. Ganti layanan atau model kapan saja dari tombol nama model di atas kolom ketik.

## Mengobrol

- Obrolan disimpan di perangkat ini, paling banyak 30. Yang disematkan tidak ikut terhapus. Saat keluar dari akun, semuanya dihapus dari perangkat.
- Obrolan juga ikut dalam cadangan data aplikasi di channel Telegram-mu, tanpa fotonya, supaya kembali saat ganti perangkat. Matikan di **Pengaturan > Cadangan > Sertakan obrolan Raybot**. Kalau enkripsi drive menyala, cadangan itu juga terenkripsi.
- Tekan bintang di bawah pertanyaanmu untuk menyimpannya sebagai favorit.
- Tombol foto melampirkan gambar. Di Android ada tombol mikrofon yang memakai layar suara bawaan ponsel, jadi RayDrive tidak meminta izin mikrofon.
- Untuk bertanya soal satu file, buka menu file itu, lalu **Alat > Tanya Raybot**.
- Raybot tetap bekerja saat kamu pindah layar, dan kamu diberi tahu begitu jawabannya siap.
- **Jawaban singkat** menghemat token.

## Yang bisa diminta

- **Mencari:** "foto pantai tahun lalu", "file terbesar", "duplikat"
- **Merapikan:** membuat folder, memindah, menyalin, mengganti nama banyak file, memberi tag, menata per tahun atau per jenis
- **Mengolah:** menulis dan mengubah catatan, membaca catatan, melihat pratinjau foto untuk memberi nama atau tag
- **Menghapus dan memulihkan:** tempat sampah, hapus permanen, versi lama, salinan di perangkat
- **Membaca dokumen:** PDF, Word, Excel, PowerPoint, OpenDocument, dan EPUB. PDF hasil pindaian hanya bisa dibaca kalau dipindai lewat RayDrive di Android
- **Mengotomatiskan:** folder pintar, aturan otomatis, pengingat file, cek cadangan
- **Mendengar rekaman:** menulis isi rekaman suara dan merangkumnya
- **Bersih-bersih dan laporan:** foto mirip, buram, atau screenshot lama, dan laporan bulanan
- **Menyimpan dari tautan:** mengunduh file dari tautan https yang kamu berikan
- **Mengolah PDF:** gabung, ambil atau urutkan halaman, putar, dan foto jadi PDF
- **Mengatur aplikasi:** cadangan, transfer, tema dan pengaturan lain, drive, daftar putar, Google Drive dan OneDrive, tautan berbagi

## Batas yang dijaga aplikasi

- Menghapus, mengosongkan sampah, membuat tautan publik, mengunduh dari tautan, dan menghapus salinan di perangkat **selalu** meminta persetujuan. Daftar file di kartu persetujuan dibuat oleh aplikasi, bukan oleh AI.
- Memindah, mengganti nama, dan memberi tag langsung dilakukan dan bisa **diurungkan**. Matikan **Langsung mengubah tanpa bertanya** kalau mau ditanya dulu.
- Isi dokumen, catatan, dan pratinjau foto baru dikirim setelah kamu setuju, kecuali **Membaca isi file** dinyalakan.
- File tersembunyi tidak pernah dikirim.

## Yang dikirim ke layanan AI

Permintaanmu, isi obrolan yang sedang dibuka, serta nama, folder, ukuran, tanggal, dan tag file yang cocok. Foto yang kamu lampirkan dan teks dokumen yang kamu izinkan dibaca juga dikirim. Selain itu, file aslinya tidak dikirim. Cara layanan menyimpan data itu mengikuti ketentuan layanan yang kamu pilih.

## Tanpa API key

Pencarian pintar berjalan di perangkat tanpa layanan AI. Contoh: `foto bulan lalu di atas 10 MB`, `video 2025`, `tag:liburan`, `pdf tahun ini`, `belum dicadangkan`.

Di Android, tulisan di dalam foto bisa ikut dicari. Nyalakan **Baca teks dalam foto**. Pengenalannya memakai ML Kit dari Google dan berjalan di ponsel, jadi fotonya tidak dikirim. ML Kit dapat mengirim data pemakaian anonim ke Google.

## Merangkum rekaman

Pilih sebuah rekaman, buka **Alat → Rangkum rekaman**, lalu kirim. Raybot meminta izin sebelum
rekaman dikirim, menuliskan isinya, lalu merangkumnya. Isi rekaman disimpan di perangkat, jadi bisa
dicari dan bertanya lagi tidak menghabiskan biaya kedua.

| Layanan | Bisa mendengar? | Ukuran paling besar |
| --- | --- | --- |
| Gemini | Ya | 14 MB |
| OpenAI | Ya, memakai model `gpt-transcribe` | 25 MB |
| OpenRouter | Tergantung modelnya | 14 MB |
| Layanan lain | Kalau servernya punya `/audio/transcriptions` | 25 MB |
| Claude | Tidak | – |

Kalau kamu memakai Claude tetapi juga menyimpan key Gemini atau OpenAI, key itulah yang dipakai untuk
mendengar, sedangkan rangkumannya tetap dari Claude.

## Riwayat, file sementara, dan arsip

Raybot bisa menceritakan apa yang berubah belakangan ini, mengurungkannya, membuat file terhapus
sendiri setelah beberapa hari, dan mengekstrak arsip. Semua yang mengubah isi drive tetap minta izin
sesuai pengaturan izin asisten. Isi folder terkunci tidak terlihat oleh Raybot kecuali foldernya
sedang kamu buka.
