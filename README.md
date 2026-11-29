# universe-music-v2


## Sumber musik

`HybridSource` memakai InnerTubeX dulu, lalu NewPipeExtractor kalau gagal (search maupun stream).

## Fitur

- Beranda, Cari (genre + riwayat), Koleksi (playlist, folder, artis, riwayat)
- Pemutar layar penuh dengan lirik tersinkron dari [LRCLIB](https://lrclib.net)
- Putar berikutnya, antrean, radio lagu, autoplay, pewaktu tidur, kecepatan putar
- Lagu yang Disukai, bagikan lagu, geser mini player untuk ganti lagu
- Geser lagu ke kanan untuk menambahkannya ke antrean
- Profil lokal dan pengaturan (autoplay, lewati hening, kualitas audio, sesi pribadi, cache)

## Login dan playlist bersama

Butuh project Firebase gratis; lihat [docs/FIREBASE.md](docs/FIREBASE.md).

## Offline Mode

Library → Playlists → Offline Mode memutar file `.mp3`/`.m4a` di `Music/UNIVERSE MUSIC`.

## Build

GitHub: tab **Actions** → **Build APK** → unduh artifact `universe-music-debug`.

Lokal: JDK 21, Android SDK 37, Gradle 9.8.2, lalu `gradle :app:assembleDebug`.

## Catatan

Memakai API YouTube yang tidak resmi: bisa rusak kapan saja dan dapat melanggar ketentuan YouTube.

## Lisensi

GPL-3.0
