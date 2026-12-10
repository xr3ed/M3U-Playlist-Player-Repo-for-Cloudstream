# Desain Integrasi BiliTVXR

## Tujuan & Latar Belakang
Mengimpor plugin `BilibiliProvider` dari `E:\proyyek\cloudsterm\xr3ed Repo\BilibiliProvider` ke repo `M3U-Playlist-Player-Repo-for-Cloudstream` dengan identitas `BiliTVXR`, mengikuti arsitektur standar repo ini (`SecurityHelper` + prebuilt-only CI) dan memperbaiki bug kritis yang ditemukan saat audit kode serta pengujian live endpoint `api.bilibili.tv`.

## Ruang Lingkup
- **Goals:**
  - Modul `BiliTVXR` terpasang `verifyApp` & `registerBlockedProvider` dari `shared/src/main/kotlin/com/lagradost/SecurityHelper.kt`.
  - Subtitle berfungsi dengan memperbaiki query parameter `episode_id` (sebelumnya `ep_id` yang mengembalikan `data: null`).
  - Beranda memakai feed resmi `ogv/timeline` dan pencarian kategori memprioritaskan `ogv` (bukan didominasi klip `ugc` acak), dengan URL query ter-encode.
  - `quickSearch` mengembalikan `search(query, 1)?.items ?: emptyList()`.
  - Pemutaran bersih: menghapus emit link HTML `"Web Player (Open in Browser)"` dan link dummy `geo-restricted` / `premium`, menambahkan mapping kualitas `240P` (`6`) & `144P` (`5`), menyamakan header `Origin` pada alt stream, dan menghapus dead code.
  - Rilis prebuilt ke `prebuilts/BiliTVXR.cs3` dan `prebuilts/prebuilts.json`, sementara source `BiliTVXR/` di-ignore di `.gitignore` dan masuk `disabled` di `settings.gradle.kts`.
- **Non-Goals:**
  - Belum menyertakan UI login/input cookie `SESSDATA` di `openSettings` (berjalan dalam mode guest: maksimal 480P pada konten berlisensi yang membatasi guest).
- **Anti-Goals:**
  - Tidak men-commit folder source `BiliTVXR/` atau nilai secret `local.properties` ke Git.

## Pendekatan yang Dipertimbangkan
1. **Port + Fix Kritis (`BiliTVXR`) — Dipilih:** Port kode, pasang `SecurityHelper`, perbaiki seluruh bug API & feed di atas, lalu build sebagai prebuilt `.cs3`. Cocok karena langsung layak pakai tanpa overengineering UI akun.
2. **Port Minimal (`As-Is + SecurityHelper`) — Ditolak:** Lebih cepat, namun subtitle mati (`data: null`) dan beranda penuh klip `ugc` acak.
3. **Port + Fix + Cookie `SESSDATA` — Ditunda:** Menambah opsi cookie di `openSettings` untuk 720p/1080p; dapat ditambahkan di versi berikutnya setelah v1 stabil.

## Rincian Perubahan
1. **Konfigurasi Modul (`BiliTVXR/build.gradle.kts`):**
   - `version = 1`, `namespace = "com.xr3ed.bilitvxr"`, `authors = listOf("xr3ed")`, `status = 1`, `language = "id"`.
   - `sourceSets` menyertakan `${project.rootDir}/shared/src/main/kotlin` dan `buildConfig = true`.
2. **Plugin Entry (`BiliTVXRPlugin.kt`):**
   - Memanggil `verifyApp(context, BuildConfig.CLONER_SIGNATURE, BuildConfig.BYPASS_PASSWORD)`; jika gagal, panggil `registerBlockedProvider(this, "BiliTVXR")` dan return.
   - Mendaftarkan `BiliTVProvider()`.
3. **Provider (`BiliTVProvider.kt`):**
   - Perbaikan `loadSubtitles`: endpoint `$WEB_API/subtitle?episode_id=$epId&platform=web&s_locale=en_US` dan mapping `lang` / `langDoc`.
   - Perbaikan `mainPage` & `getMainPage`: tab `Update Terbaru` memakai `ogv/timeline`, tab `Rekomendasi` dan kategori memakai `search_v2` dengan `URLEncoder.encode` yang memprioritaskan item `ogv` sebelum `ugc`.
   - Perbaikan `quickSearch`: mengembalikan `items` hasil pencarian.
   - Perbaikan `loadLinks` & `tryPlayurlApi`: hapus link web player HTML dan URL palsu `geo-restricted`/`premium`; tangani error akses dengan `ErrorLoadingException` saat tidak ada stream valid; tambah mapping `6 -> 240P` & `5 -> 144P`, label codec bila ada, serta header `Origin` konsisten.
4. **Integrasi Repo:**
   - Tambah `/BiliTVXR/` ke `.gitignore`.
   - Tambah `"BiliTVXR"` ke `disabled` (blok `isCI` dan `else`) di `settings.gradle.kts`.
   - Build lokal `.\gradlew :BiliTVXR:make`, salin `BiliTVXR\build\BiliTVXR.cs3` ke `prebuilts\BiliTVXR.cs3`, dan perbarui `prebuilts\prebuilts.json`.
