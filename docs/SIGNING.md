# Tanda tangan APK

Android hanya mau memasang versi baru di atas versi lama kalau keduanya ditandatangani dengan kunci
yang sama. Tanpa langkah di bawah, setiap APK dari GitHub memakai kunci sekali pakai, jadi versi lama
harus dihapus dulu dan data di HP ikut hilang.

Langkah ini cukup dilakukan **satu kali**.

> Simpan file `raydrive.jks` dan kata sandinya di tempat aman, misalnya pengelola kata sandi. Kalau
> hilang, APK baru tidak bisa lagi dipasang di atas yang lama. Jangan pernah menaruhnya di repo atau
> mengirimnya ke orang lain: siapa pun yang memilikinya bisa membuat aplikasi palsu yang dianggap
> sebagai pembaruan RayDrive.

## 1. Buat kuncinya

**Di komputer** yang punya Java atau Android Studio, buka terminal lalu jalankan:

```
keytool -genkeypair -v -keystore raydrive.jks -storetype PKCS12 -alias raydrive -keyalg RSA -keysize 4096 -validity 10000
```

**Di HP Android**, pasang [Termux](https://termux.dev), lalu jalankan:

```
pkg install openjdk-21
keytool -genkeypair -v -keystore raydrive.jks -storetype PKCS12 -alias raydrive -keyalg RSA -keysize 4096 -validity 10000
```

Kamu akan diminta membuat kata sandi. Pertanyaan nama dan organisasi boleh dikosongkan; jawab `yes`
di akhir.

## 2. Ubah kuncinya menjadi teks

| Sistem | Perintah |
| --- | --- |
| Windows (PowerShell) | `[Convert]::ToBase64String([IO.File]::ReadAllBytes("raydrive.jks")) \| Set-Clipboard` |
| macOS | `base64 -i raydrive.jks \| pbcopy` |
| Linux | `base64 -w0 raydrive.jks` |
| Termux | `base64 -w0 raydrive.jks` |

Di Windows dan macOS hasilnya langsung tersalin. Di Linux dan Termux, salin teks panjang yang muncul.

## 3. Simpan di GitHub

Buka repo RayDrive di GitHub, lalu **Settings → Secrets and variables → Actions → New repository
secret**. Buat empat secret ini:

| Nama | Isi |
| --- | --- |
| `KEYSTORE` | Teks panjang dari langkah 2 |
| `KEYSTORE_PASSWORD` | Kata sandi dari langkah 1 |
| `KEY_ALIAS` | `raydrive` |
| `KEY_PASSWORD` | Kata sandi yang sama |

Isi secret tidak bisa dilihat lagi setelah disimpan dan tidak muncul di catatan build.

## 4. Jalankan build

Buka **Actions → Build → Run workflow**. APK dari build itu dan seterusnya memakai kuncimu.

Sekali ini saja, hapus RayDrive versi lama sebelum memasang APK pertama yang ditandatangani dengan
kunci barumu. Sebelum menghapus:

1. Buka **Pengaturan → Cadangan → Data aplikasi**, lalu tekan **Cadangkan sekarang**.
2. Kalau enkripsi menyala, cadangkan juga kunci enkripsi di **Pengaturan → Keamanan**.

Setelah masuk lagi, RayDrive menawarkan untuk memulihkan data itu.
