# Persetujuan sebelum production, dan cegah versi lama

**Tanggal:** 10 Desember 2026
**Branch:** `ci/production-approval`

Perubahan yang sama dipasang di 4 repo backend: api-gateway, auth-service, career-service, dan notification-service.

## Masalah

1. Setiap merge ke `main` langsung membuat image berlabel `production`. Server memasang image itu otomatis dalam beberapa menit, tanpa ada langkah persetujuan.
2. Kalau tombol **Re-run** ditekan pada workflow lama, image versi lama diberi label `production` lagi. Server lalu turun ke versi lama tanpa ada yang sadar.

## Perbaikan

- **Langkah `publish` sekarang memakai environment `production`.** GitHub menghentikan workflow sampai pemilik repo menekan **Approve and deploy**. Tes tetap berjalan otomatis sebelumnya.
- **Langkah pertama `publish` mengecek apakah commit-nya masih yang terbaru di `main`.** Pengecekan dilakukan setelah disetujui, karena persetujuan bisa datang berjam-jam kemudian. Kalau sudah ada commit yang lebih baru, workflow berhenti dengan pesan error yang jelas, dan label `production` tidak disentuh.
- Aturan `concurrency` yang sudah ada tetap dipakai, jadi dua publish tidak berjalan bersamaan.

## Yang harus disiapkan di GitHub (sebelum merge)

Buka repo, lalu Settings, lalu Environments, lalu **New environment** bernama `production`:
- centang **Required reviewers**, lalu tambahkan akun pemilik repo;
- jangan centang **Prevent self-review**, karena repo ini dikerjakan sendiri.

Kalau environment ini belum dibuat, GitHub akan membuatnya otomatis **tanpa** persetujuan, dan publish langsung jalan seperti dulu.

## Verifikasi

- Keempat file workflow dibaca ulang dengan parser YAML: `publish` memakai environment `production`, dan langkah pertamanya adalah pengecekan commit.
- Skrip pengecekan dicoba ke repo asli: commit terbaru di `main` lolos, sedangkan commit sebelumnya dihentikan (exit 1).

## Cara mundur ke versi lama dengan sengaja

Tombol Re-run tidak bisa lagi dipakai untuk ini. Caranya: buat PR yang membatalkan perubahan (`git revert`), merge, lalu setujui deploy-nya.
