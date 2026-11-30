# CI: jar dibangun sekali, Docker tidak mengunduh Maven lagi

**Tanggal:** 30 November 2026
**Branch:** `ci/build-jar-once`
**Sama dengan:** career-service PR `ci/build-jar-once` (sudah di-merge dan terbukti di main).

## Jadi, sebenarnya ini ngapain?

Job `publish` dulu membangun image dengan `Dockerfile` multi-stage yang menjalankan `./mvnw package` **di dalam Docker**. Akibatnya Maven dan semua dependency diunduh lagi dari Maven Central tanpa cache, padahal job test baru saja mengunduhnya dengan cache.

Maven Central kadang menolak runner GitHub (429). Ini sudah terjadi di CI repo ini (27 Nov) dan di career-service (30 Nov, ditolak dalam 0,15 detik). Setiap penolakan menggagalkan publikasi image, walaupun semua test lulus.

## Perbaikan
1. Job `publish` memasang Java **dengan cache Maven**, lalu membangun jar sekali → `target/app.jar`.
2. Image dibangun dari **`Dockerfile.ci`**: hanya runtime JRE yang menyalin jar itu (user, flag JVM, dan port tetap sama). Docker tidak menjalankan Maven.
3. `.dockerignore` mengizinkan `target/app.jar`.
4. `Dockerfile` multi-stage lama tetap ada untuk build di luar CI.

**Dampak ke production:** tidak ada perubahan perilaku. Image tetap `:production` + `sha-<commit>`, dan timer CD men-deploy-nya seperti biasa, dengan rollback otomatis kalau tidak sehat.

## Verifikasi
- Lokal: jar dibangun, image `Dockerfile.ci` dibangun untuk `linux/amd64`. User 10001, port benar. Container gateway mencapai **readiness UP**.
- Bukti akhir ada di run `main` setelah merge: log `publish` tidak berisi `wget ... apache-maven`, dan image `:production` terbit.
