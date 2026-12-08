# Batas permintaan untuk forgot / reset password

**Tanggal:** 8 Desember 2026
**Branch:** `feat/password-reset-rate-limit`

Bagian dari fitur "Forgot password". Auth-service menambah dua endpoint publik, dan gateway sekarang membatasi keduanya per IP.

## Yang berubah

- Route baru `auth-password-reset` untuk `POST /api/auth/forgot-password` dan `POST /api/auth/reset-password`.
- Batasnya 5 permintaan per menit per IP. Tiap path dihitung sendiri-sendiri, sama seperti login dan daftar.
- Lewat dari batas, gateway menjawab `429` tanpa meneruskan ke auth.
- Env baru: `AUTH_PASSWORD_RESET_RATE_CAPACITY` dan `AUTH_PASSWORD_RESET_REFILL_TOKENS` (default 5). Sudah ditambahkan di README dan `.env.example`.

## Kenapa perlu dua lapis

- **Auth** membatasi 3 email reset per alamat email per jam. Ini melindungi satu inbox dari banjir email.
- **Gateway** membatasi per IP. Ini mencegah satu orang mencoba ribuan alamat email berbeda, karena batas di auth tidak menangkap pola itu.

Sebelumnya kedua path ini jatuh ke route `auth-service` umum yang tidak punya batas sama sekali.

## Verifikasi

- `mvnw test`: 73 tes lulus (sebelumnya 71).
- Tes baru `PasswordResetRateLimitIntegrationTest`: kedua path bisa diakses tanpa login, lalu permintaan ketiga dijawab `429` (batas diset 2 di tes).

## Deploy

Aman di-deploy kapan saja. Kalau auth belum diperbarui, kedua path hanya akan dijawab 404 oleh auth.
