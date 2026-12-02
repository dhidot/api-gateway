# Jalur admin di gateway (CMS tahap 2)

**Tanggal:** 2 Desember 2026
**Branch:** `feat/admin-route`

## Alurnya

1. Permintaan ke `/api/admin/**` datang dengan token login.
2. Gateway memeriksa token: asli, belum kedaluwarsa, dan belum dicabut.
3. Gateway meneruskannya ke auth-service.
4. auth-service memeriksa di database apakah pemiliknya ADMIN.

## Keputusan

- **Peran diperiksa auth-service.** Token tidak berisi peran. Dengan begitu, perubahan peran langsung berlaku.
- **Hanya GET dan POST.** Metode lain tidak diteruskan.
- **Batas 120 permintaan per menit per akun.** Path tidak ikut menjadi kunci, karena berisi ID user.
- `authClientKeyResolver` diberi `@Primary`, karena sekarang ada dua `KeyResolver`.

## Verifikasi

`mvnw clean verify`: 69 test lulus, 6 di antaranya baru.

## Belum aktif dari internet

Caddy belum meneruskan `/api/admin/*`. Itu dibuka di tahap 5.
