# pg-notif-apk

Aplikasi Android pendamping [pg-notif-web](https://github.com/fandiplay/pg-check-web):
memantau notifikasi e-wallet di HP penerima pembayaran, lalu meneruskan
nominalnya ke server untuk dicocokkan dengan order berkode unik.

Aplikasi ini **tidak memutuskan pembayaran lunas** — keputusan selalu di
server. Tugasnya cuma: dengar notifikasi → kirim (ditandatangani HMAC) →
antrekan & retry kalau gagal → heartbeat tiap 5 menit supaya HP mati
ketahuan.

## Cara kerja

- `NotifListenerService` — hanya package yang dikonfigurasi (default
  `id.dana,com.shopee.id`), hanya notifikasi yang mengandung nominal `Rp…`.
  Notifikasi lain tidak dikirim ke mana-mana.
- `Sender` — POST JSON ke `<server>/api/webhook/notification` dengan header
  `x-signature` = HMAC-SHA256(body, WEBHOOK_SECRET).
- `HeartbeatService` — foreground service, ping `/api/heartbeat` tiap
  5 menit, sekaligus bikin proses lebih sulit dimatikan battery saver.
- `MainActivity` — layar pengaturan + status + log yang kelihatan.

Tanpa dependency eksternal: murni Android framework, Kotlin, minSdk 26.

## Build APK

Tidak perlu Android Studio. Setiap push ke `main` menjalankan GitHub
Actions (`.github/workflows/build-apk.yml`).

> Catatan: file workflow itu harus ditambahkan manual sekali oleh pemilik
> repo (GitHub → Add file → Create new file → nama
> `.github/workflows/build-apk.yml`), karena aplikasi yang mem-push repo
> ini tidak punya izin `workflows` dari GitHub. Isi filenya ada di riwayat
> chat / salinan lokal proyek.

1. Buka tab **Actions** repo ini → run terakhir → unduh artifact
   `pg-notif-apk-debug`.
2. Install APK-nya di HP penerima (izinkan install dari sumber ini).

Build lokal kalau punya Android Studio: buka folder ini, Run. Wrapper
Gradle tidak di-commit (file biner), CI yang men-generate-nya.

## Setup di HP penerima

1. Isi URL server pg-notif-web (HTTPS, atau `http://127.0.0.1:3300` kalau
   servernya jalan lokal di Termux HP yang sama — cleartext hanya diizinkan
   ke localhost) + `WEBHOOK_SECRET` yang sama
   persis dengan `.env` server + package aplikasi penerima QRIS kamu.
   **Package harus sesuai QRIS-nya**: DANA `id.dana`, Shopee `com.shopee.id`.
   Salah package = notifikasi asli tidak akan pernah terkirim.
2. Tekan **Simpan**, lalu **1. Izinkan akses notifikasi** → aktifkan
   PG Notif Listener di pengaturan sistem.
3. Tekan **2. Whitelist battery saver** → izinkan. Di HP OPPO/ColorOS ini
   wajib, kalau tidak listener dimatikan diam-diam. Sekalian kunci aplikasi
   di recent apps dan matikan "hemat baterai" untuk aplikasi e-wallet-nya.
4. **Mulai heartbeat**, lalu **Tes kirim ke server** — log harus bilang
   `Tes OK`, dan `/healthz` di server menunjukkan heartbeat terbaru.
5. Tes pembayaran nominal kecil: log menampilkan notifikasi terkirim dan
   server membalas `matched: true`.

## Keamanan & batasan

- APK ini **pribadi, jangan disebar**. Secret di dalamnya bisa diekstrak
  siapa pun yang memegang file-nya; orang dengan secret bisa memalsukan
  notifikasi pembayaran ke server kamu.
- HP harus online, e-wallet login, notifikasi e-wallet aktif. Kalau HP
  mati, pembayaran tetap masuk ke e-wallet tapi order tidak terverifikasi
  otomatis — cek manual dari mutasi.
- Format teks notifikasi e-wallet bisa berubah; parser nominal ada di
  `NotifListenerService.parseAmount`. Kalau log bilang "tanpa nominal"
  padahal ada pembayaran, formatnya berubah dan parser perlu disesuaikan
  dari contoh notifikasi aslinya.
