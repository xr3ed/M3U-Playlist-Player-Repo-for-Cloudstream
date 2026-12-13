# TokusatsuIndoXR Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Membangun plugin CloudStream baru `TokusatsuIndoXR` untuk situs `https://www.tokusatsuindo.com` sesuai standar repo `xr3ed` (`SecurityHelper`, ekstraksi 3-layer `player.tokusatsuindo.com` + Google Drive playback tahan kuota, Smart Series Resolution, unit test Robolectric + `LocalTestServer`, dan rilis prebuilt `prebuilts/TokusatsuIndoXR.cs3` + `prebuilts/prebuilts.json`).

**Architecture:** Modul lokal `TokusatsuIndoXR/` memakai `sourceSets` ke `shared/src/main/kotlin` (`SecurityHelper.kt`) dan memisahkan tanggung jawab menjadi 4 file utama (`TokusatsuIndoXRPlugin.kt`, `TokusatsuIndoModels.kt`, `TokusatsuIndoXR.kt`, `TokusatsuIndoExtractors.kt`). Konstruktor `TokusatsuIndoXR(mainUrl, playerBase, driveBase, driveApiBase)` dan `TokusatsuIndoExtractors` mengizinkan injeksi URL base lokal agar seluruh alur beranda, pencarian, detail seri/episode, serta ekstraksi 3-layer playback dapat diuji deterministik secara offline memakai `LocalTestServer` + Robolectric. Source `TokusatsuIndoXR/` masuk `.gitignore` dan `settings.gradle.kts` (`disabled`), sedangkan hasil build lokal `.cs3` dan `prebuilts/prebuilts.json` yang di-commit untuk pipeline prebuilt-only CI.

**Tech Stack:** Kotlin, Cloudstream3 (`com.lagradost:cloudstream3:pre-release`), OkHttp / NiceHttp, Jsoup `1.22.1`, Jackson (`jacksonObjectMapper`) / `org.json`, JUnit 4 + Robolectric `4.11.1`, `java.net.ServerSocket` (`LocalTestServer`), Gradle (`.\gradlew :TokusatsuIndoXR:testDebugUnitTest` & `.\gradlew :TokusatsuIndoXR:make`).

**Source Target:** `https://www.tokusatsuindo.com` (evidence terverifikasi per 2026-12-13).

---

## Global Constraints

- **Identitas modul & plugin:** folder `TokusatsuIndoXR/`, `name = "TokusatsuIndoXR"`, `internalName = "TokusatsuIndoXR"`, `namespace = "com.xr3ed.tokusatsuindoxr"`, `authors = listOf("xr3ed")`, `language = "id"`, `status = 1`, `version = 1`, `isCrossPlatform = false`, `tvTypes = listOf("TvSeries", "Movie", "AsianDrama", "OVA")`, `iconUrl = "https://www.tokusatsuindo.com/wp-content/uploads/2018/12/cropped-233.png"`.
- **Proteksi `SecurityHelper`:** `TokusatsuIndoXR/build.gradle.kts` wajib menyertakan `buildFeatures { buildConfig = true }` dan `sourceSets { getByName("main").java.srcDirs("src/main/kotlin", "${project.rootDir}/shared/src/main/kotlin") }`. `TokusatsuIndoXRPlugin.load(context)` wajib memanggil `if (!verifyApp(context, BuildConfig.CLONER_SIGNATURE, BuildConfig.BYPASS_PASSWORD)) { registerBlockedProvider(this, "TokusatsuIndoXR"); return }` sebelum `registerMainAPI` atau `registerExtractorAPI`.
- **Dilarang hardcode secret / API key:** `CLONER_SIGNATURE` dan `BYPASS_PASSWORD` dibaca murni dari `BuildConfig` (otomatis disuntikkan oleh root `build.gradle.kts` dari `local.properties` / environment). API key publik Google Drive (`workspacevideo-pa.googleapis.com`) **tidak boleh** di-hardcode sebagai literal di kode; harus diekstrak dinamis dari HTML halaman `https://drive.google.com/file/d/{fileId}/preview` menggunakan regex lalu di-cache di memori.
- **Prebuilt-only CI:** `/TokusatsuIndoXR/` wajib masuk `.gitignore` pada bagian `# Ignore source codes of prebuilt plugins`, dan `"TokusatsuIndoXR"` wajib ditambahkan ke daftar `disabled` di `settings.gradle.kts` baik pada cabang `if (isCI)` maupun `else` (blok `else` sudah menggunakan `.filterNot { targetTasks.contains(it, ignoreCase = true) }` sehingga `.\gradlew :TokusatsuIndoXR:*` tetap jalan lokal). Source `TokusatsuIndoXR/` **tidak boleh** di-commit ke Git; hanya `.gitignore`, `settings.gradle.kts`, `prebuilts/TokusatsuIndoXR.cs3`, `prebuilts/prebuilts.json`, dan dokumentasi rencana/validasi yang di-commit.
- **No Fake/Ad Links:** Dilarang meng-emit URL safelink (`sfe.ad`), halaman HTML error (`text/html`), JSON error (`application/json` 403 `downloadQuotaExceeded`), URL dummy, atau link halaman web sebagai `ExtractorLink`. Jika 0 link video valid dihasilkan, `loadLinks()` wajib melempar `ErrorLoadingException` informatif, bukan `return true` kosong.
- **JVM Memory Guard Unit Test:** `TokusatsuIndoXR/build.gradle.kts` wajib menyertakan:
  ```kotlin
  testOptions {
      unitTests.all {
          it.jvmArgs("-Xms64m", "-Xmx256m", "-XX:+UseSerialGC")
      }
  }
  ```

---

## Ringkasan Evidence Source Empiris (`https://www.tokusatsuindo.com`)

Seluruh desain selector, endpoint, dan alur ekstraksi di rencana ini mengacu pada bukti respons aktual situs per **2026-12-13** (jangan mengarang selector atau domain di luar daftar terverifikasi ini):

### 1. Platform & Aksesibilitas
- CMS: WordPress + custom plugin `g-movie-portal` (`v1.15.9`, body class `gmp-body`) + tema/plugin turunan `muvipro` + `List Category Posts` (`ul.lcp_catlist`).
- Proteksi jaringan: Berjalan di belakang Cloudflare, namun seluruh endpoint HTML, `wp-json`, dan `player.tokusatsuindo.com` mengembalikan `HTTP 200 OK` langsung dengan `User-Agent` browser desktop normal tanpa JS/Turnstile challenge.

### 2. Struktur Beranda (`/`) & Kategori Taxonomy Resmi
- **Beranda (`/`):** Memiliki 3 section utama berisi card `article.gmp-card`:
  1. `section.gmp-shell.gmp-section` ("Movie & Special", 12 card)
  2. `section.gmp-shell.gmp-section.gmp-airing-section` ("Series Tayang", 6 card)
  3. `section.gmp-shell.gmp-section` ("Last Post", 15 card, pagination `/?gmp_page=2..430`, tombol next `a.next.page-numbers`)
- **Kategori Taxonomy Resmi (Terverifikasi `HTTP 200`, masing-masing mengembalikan 15 `article.gmp-card` per halaman + pagination `?gmp_page=N`):**
  - `https://www.tokusatsuindo.com/` -> `"Terbaru"` (atau `"Last Post"`; homepage juga memuat section `"Movie & Special"` dan `"Series Tayang"` di tab beranda)
  - `https://www.tokusatsuindo.com/kamen-rider/` -> `"Kamen Rider"` (`id=1`, 2.106 posts, 42 subkategori seri)
  - `https://www.tokusatsuindo.com/super-sentai/` -> `"Super Sentai"` (`id=61`, 2.510 posts, 51 subkategori seri)
  - `https://www.tokusatsuindo.com/ultraman/` -> `"Ultraman"` (`id=96`, 784 posts, 28 subkategori seri)
  - `https://www.tokusatsuindo.com/garo/` -> `"Garo"` (`id=21`, 180 posts, 11 subkategori seri)
  - `https://www.tokusatsuindo.com/other-tokusatsu/` -> `"Other Tokusatsu"` (`id=76`, 988 posts, 33 subkategori seri)
  - `https://www.tokusatsuindo.com/movie/` -> `"Movie & Special"` (`id=17`, 431 posts)
  - `https://www.tokusatsuindo.com/movie/movie-kamen-rider/` -> `"Movie Kamen Rider"` (`id=8119`, 240 posts)
  - `https://www.tokusatsuindo.com/movie/movie-super-sentai/` -> `"Movie Super Sentai"` (`id=8120`, 117 posts)
  - `https://www.tokusatsuindo.com/movie/movie-ultraman/` -> `"Movie Ultraman"` (`id=8121`, 45 posts)
  - `https://www.tokusatsuindo.com/movie/movie-other/` -> `"Movie Other"` (`id=8122`, 32 posts)
- **Peringatan Penting Menu Navigasi vs Taxonomy Archive:**
  - Link menu header `/kamen-rider-2/`, `/super-sentai2/`, `/ultraman2/`, dan `/movie-special/` adalah **WordPress Page** (memakai `.gmp-page-content`, bukan grid `article.gmp-card` dan tidak memakai `?gmp_page=N`). Jangan masukkan Page index tersebut ke `mainPage` kategori grid; gunakan endpoint taxonomy resmi di atas (`/kamen-rider/`, `/super-sentai/`, `/ultraman/`, `/garo/`, `/other-tokusatsu/`, `/movie/`).
  - Halaman seri individual (seperti `/kamen-rider-2/kamen-rider-gavv/` atau `/kamen-rider-2/kamen-rider-kuuga/`) adalah WordPress Page berisi poster, sinopsis `<p>`, serta daftar episode lengkap di `ul.lcp_catlist li a` (diurutkan terbaru-ke-lama, wajib di-reverse agar urut Episode 1 -> Terbaru). Halaman seperti `/movie-special/` memakai `.pt-cv-content-item`.

### 3. Selector Card & Pagination
- **Card (`article.gmp-card`):**
  - Judul & Link: `h3 a[href]` (fallback `a.gmp-card__poster[href]` & atribut `aria-label` atau `img[alt]`)
  - Poster: `a.gmp-card__poster img` (`src`, fallback `data-src` / `data-lazy-src`)
  - Daftar Genre/Subkategori: `.gmp-card__genres a[href]`
- **Pagination:**
  - URL halaman ke-`N` (`N > 1`): tambahkan query parameter `gmp_page={N}` (pakai `?gmp_page=N` jika URL belum memiliki query string, atau `&gmp_page=N` jika sudah ada `?` mis. pada pencarian).
  - Deteksi `hasNext`: `document.selectFirst("a.next.page-numbers") != null`.

### 4. Search Endpoint
- `GET {mainUrl}/?s={URLEncoder.encode(query, "UTF-8")}` (dan `&gmp_page={page}` untuk halaman > 1).
- Mengembalikan grid `.gmp-grid article.gmp-card` (15 item/halaman) dengan pagination `a.next.page-numbers`.

### 5. Halaman Detail Post (`article.gmp-detail`)
Terbukti konsisten dari postingan tahun 2017 (`Denji Sentai Megaranger`, `Kamen Rider Kuuga`) hingga tahun 2026 (`Kamen Rider Zeztz`, `Kamen Rider My-Th`, `Kakusei Hunter Omegahorn`):
- **Judul:** `.gmp-detail__copy h1`
- **Poster:** `img.gmp-detail__poster[src]` (catatan: sering berupa thumbnail `-170x255.jpg`; dapat dinormalisasi atau dipakai langsung jika ukuran penuh tidak tersedia, dengan fallback `meta[property="og:image"]`).
- **Meta:** `.gmp-detail__meta > span` berisi rating (`★ 8.5`), tahun rilis (mis. `2026` / `2016`), dan `.gmp-detail__genres a[href]`.
- **Genre vs Subkategori Seri:** `.gmp-detail__genres a[href]` memuat campuran tag induk (`kamen rider`, `super sentai`, `ultraman`, `garo`, `other tokusatsu`, `movie & special`, `sub indonesia`, `sub english`) dan **subkategori seri spesifik** (contoh: `<a href="https://www.tokusatsuindo.com/kamen-rider/kamen-rider-my-th/">Kamen Rider My-Th</a>`, `<a href="https://www.tokusatsuindo.com/kamen-rider/kamen-rider-kuuga/">kamen rider kuuga</a>`).
- **Link Iklan / Safelink (Wajib Diabaikan):** `.gmp-player-resources a[href*="sfe.ad"]`, `aside.gmp-ad-slot`, dan tag `<script>` di dalam `.gmp-page-content`.
- **Next Episode & Rekomendasi:** `nav.gmp-next-episode a[href]` dan `section.gmp-recommendations article.gmp-card`.
- **Player Embed Container:**
  - Label Tab: `.gmp-player-tabs button[data-player-tab]` (mis. `"Player 1"`, `"Player 2"`).
  - Panel Embed: `.gmp-player-panel[data-player-panel]` -> `.gmp-player-frame[data-embed]`.
  - Nilai `data-embed` adalah **Base64** dari markup HTML `<iframe src="https://player.tokusatsuindo.com/x/?t=..." ...>` (terverifikasi dari `movie-portal.js` baris 203). Tidak perlu simulasi countdown 5 detik atau bypass anti-adblock.

### 6. WP REST API (`/wp-json/wp/v2/`) untuk Smart Series Resolution
- `GET {mainUrl}/wp-json/wp/v2/categories?slug={slug}&_fields=id,name,count,description` -> mengembalikan array JSON kategori untuk mendapatkan `id` subkategori seri (mis. `kamen-rider-my-th` -> `id=8880`).
- `GET {mainUrl}/wp-json/wp/v2/posts?categories={catId}&per_page=100&page={p}&_fields=id,date,link,title,categories` -> mengembalikan hingga 100 post/episode per request dalam urutan terbaru-ke-lama (`X-WP-TotalPages` di header atau cek `size == 100`).
- Jika endpoint `wp-json` gagal/diblokir, fallback ke scraping HTML arsip subkategori (`{subcatUrl}?gmp_page=1..N`) yang menampilkan `article.gmp-card`.

### 7. Alur Video Player (`player.tokusatsuindo.com`) -> Resolusi 3-Layer + Fallback
Alur nyata yang terverifikasi pada `tokusatsuindo.com`:
1. Decode Base64 `data-embed` -> ekstrak `src` iframe (`https://player.tokusatsuindo.com/x/?t=<b64>.<hmac>`). Deduplikasi jika `Player 1` & `Player 2` memiliki URL `/x/` atau `data-embed` identik.
2. `GET {xUrl}` dengan header `Referer: {mainUrl}/` -> ekstrak atribut `data-src` dari `#internalPlayerFrame`:
   `pUrl = https://player.tokusatsuindo.com/p/?t=<payload_b64url>.<sig>&start=1`
   *(Catatan: payload `t` sebelum tanda titik dapat didecode sebagai informasi cadangan berisi `file_id_1`, `file_id_2`, `google_drive_url_1`, `google_drive_url_2`, `mirror_url`, TTL `exp = +7200s`).*
3. `GET {pUrl}` dengan header `Referer: {xUrl}` -> ekstrak dari HTML:
   - `source#proxySource[data-src]` -> `streamUrl` (`https://player.tokusatsuindo.com/stream.php?t=...`)
   - `const iframeSources = [...]` (JSON array berisi objek `{"label":"Source 1","url":"https://drive.google.com/file/d/<ID>/preview","source":1}`)
4. **Ekstraksi Video 3-Layer (berurutan agar selalu mendapat kualitas terbaik & bebas kuota):**
   - **Layer 1 — `stream.php` Proxy Original (MP4 / MKV Asli):**
     Probe `streamUrl` dengan `GET` + header `Range: bytes=0-1023` dan `Referer: {pUrl}` (**tanpa** perlu mengirim cookie `GDPLAYERSESSID` yang justru memicu 403 pada beberapa kasus; cukup `User-Agent` + `Referer: {pUrl}`).
     - Terima & emit sebagai `ExtractorLinkType.VIDEO` **HANYA JIKA** `statusCode in 200..206` dan `Content-Type` diawali `video/` atau `application/octet-stream` (terbukti mengembalikan `video/mp4` atau `video/x-matroska`).
     - Jika `statusCode == 403` atau `Content-Type` mengandung `application/json` (kasus `downloadQuotaExceeded`), **jangan emit** dan lanjutkan ke Layer 2 & 3.
   - **Layer 2 — Google Drive Direct Download (`drive.usercontent.google.com`):**
     Untuk setiap `fileId` unik dari `iframeSources` (Source 1, Source 2, dst.):
     Probe `https://drive.usercontent.google.com/download?id={fileId}&export=download&confirm=t` dengan `Range: bytes=0-1023`.
     - Terima & emit sebagai `ExtractorLinkType.VIDEO` **HANYA JIKA** `statusCode in 200..206` dan `Content-Type` diawali `video/`.
     - Jika mengembalikan `200 text/html` (`"Sorry, the owner hasn't given you permission to download this file"` atau virus scan prompt), **jangan emit**.
   - **Layer 3 — Google Drive Transcoded HLS + Muxed MP4 (`workspacevideo-pa.googleapis.com`):**
     Terbukti berhasil `200 OK` dan memutar video meskipun Layer 1 terkena `403 downloadQuotaExceeded` dan Layer 2 terkunci izin download pemilik!
     - Ambil API key publik secara dinamis dari `GET {driveBase}/file/d/{fileId}/preview` dengan regex `"(AIza[0-9A-Za-z_-]{35})","https://workspacevideo-pa\.googleapis\.com"` (cache `cachedWorkspaceApiKey` di memori agar 1x fetch per sesi).
     - Panggil `GET {driveApiBase}/v1/drive/media/{fileId}/playback?key={apiKey}` dengan header `Referer: {driveBase}/` dan `Origin: {driveBase}`.
     - Jika `200 OK`:
       - `mediaStreamingData.hlsManifestUrl` (jika non-blank): emit via `M3u8Helper.generateM3u8(...)` atau `ExtractorLinkType.M3U8` dengan header `Referer: {driveBase}/` & `Origin: {driveBase}` (terbukti `200 OK application/vnd.apple.mpegurl` tanpa cookie).
       - Parse `mediaStreamingData.serializedHouseBrandPlayerResponse` (JSON string) -> `streamingData.formats`: emit setiap muxed MP4 (`itag 37` -> 1080p, `itag 22` -> 720p, `itag 59` -> 480p, `itag 18` -> 360p) sebagai `ExtractorLinkType.VIDEO` dengan header `Referer: {driveBase}/`.
       - Parse `timedTextDetails` (jika ada track subtitle/caption URL valid) -> `subtitleCallback`.
     - Jika `429 RESOURCE_EXHAUSTED` (`playback quota exhausted`): skip bersih dan lanjutkan ke `fileId` berikutnya (Source 2).
   - **Layer 4 — Fallback Host Eksternal:**
     Jika ada panel dengan `iframe src` bukan `player.tokusatsuindo.com`: bila URL `drive.google.com/file/d/{id}` jalankan Layer 2 + Layer 3; selain itu delegasikan ke `loadExtractor(iframeSrc, postUrl, subtitleCallback, callback)`.

---

## Review Focus

Daftar 6 failure mode & input edge-case kritis yang **wajib** dipin oleh unit test di tugas masing-masing:

1. **Deduplikasi Panel Player Identik:** Episode seperti *Kamen Rider Zeztz Substory Ep 2* memiliki `Player 1` dan `Player 2` dengan `data-embed` Base64 yang identik persis. `loadLinks()` wajib melakukan deduplikasi URL `/x/?t=...` sebelum fetching agar tidak melakukan HTTP request ganda maupun meng-emit link duplikat.
2. **Quota Exceeded + Locked Drive Fallback:** Ketika `stream.php` mengembalikan `403 application/json` (`downloadQuotaExceeded`) dan `drive.usercontent` mengembalikan `200 text/html` ("Can't download file"), `TokusatsuIndoExtractors` wajib membuang keduanya dan otomatis meng-emit stream HLS (`hlsManifestUrl`) serta MP4 (`formats`) dari `workspacevideo-pa.googleapis.com`.
3. **Total Failure Clean Error:** Ketika Layer 1 (`403`), Layer 2 (`text/html`), dan Layer 3 (`429 playback quota exhausted`) semuanya gagal pada semua `fileId`, `loadLinks()` wajib melempar `ErrorLoadingException` dan **tidak boleh** meng-emit link palsu atau `return true` tanpa link.
4. **Pagination `gmp_page` & URL Encoding Pencarian:** `buildPageUrl(url, page)` harus benar menghasilkan `/kamen-rider/?gmp_page=2` untuk URL tanpa query string dan `/?s=kamen+rider&gmp_page=2` untuk URL yang sudah memiliki query string, serta `URLEncoder.encode` untuk query berspasi/karakter khusus.
5. **Smart Series Resolution & Pengurutan Episode Non-Seragam:** Judul episode pada situs bervariasi (`kamen rider kuuga episode 1 sub indonesia`, `kamen rider kuuga episode 50 sub indonesia tamat`, `Kamen Rider Gavv: Guilty Parfait Sub Indonesia`, `Kamen Rider Kuuga: Special Chapter`). Parser wajib mengekstrak nomor episode secara deterministik (dan memberi nomor urut bersih untuk episode/spesial tanpa angka), mengurutkan secara menaik (`Episode 1 -> ... -> Final -> Special`), serta jatuh dengan aman ke HTML arsip subkategori atau `MovieLoadResponse` bila WP REST API gagal/item tunggal.
6. **Sanitasi Iklan, Safelink, & Tag Sampah:** Elemen `aside.gmp-ad-slot`, `<script>` popunder di `.gmp-page-content`, dan link download safelink `sfe.ad` di `.gmp-player-resources` tidak boleh masuk ke sinopsis `LoadResponse`, daftar episode, ataupun `ExtractorLink`.

---

## Pemetaan Struktur File Modul

| File | Status | Tanggung Jawab Tunggal |
| :--- | :--- | :--- |
| `.gitignore` | Modify | Menambahkan `/TokusatsuIndoXR/` di bagian `# Ignore source codes of prebuilt plugins`. |
| `settings.gradle.kts` | Modify | Menambahkan `"TokusatsuIndoXR"` ke daftar `disabled` (blok `isCI` & `else`). |
| `TokusatsuIndoXR/build.gradle.kts` | Create (git-ignored) | Konfigurasi Android library, `namespace`, `sourceSets` (`shared`), `cloudstream` metadata, `jvmArgs` test. |
| `TokusatsuIndoXR/src/main/AndroidManifest.xml` | Create (git-ignored) | Manifest minimal `<manifest />` sesuai standar modul CloudStream. |
| `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXRPlugin.kt` | Create (git-ignored) | Entrypoint `@CloudstreamPlugin` dengan guard `verifyApp(...)` + `registerBlockedProvider(...)` & `registerMainAPI`. |
| `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoModels.kt` | Create (git-ignored) | DTO Jackson untuk WP REST API (`WpCategoryDto`, `WpPostDto`, `WpRenderedText`), `workspacevideo-pa` response, `IframeSourceDto`, dan `EpisodeLoadData`. |
| `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXR.kt` | Create (git-ignored) | Implementasi `MainAPI`: `mainPage`, `getMainPage`, `search`, `quickSearch`, `load` (Smart Series Resolution + Series Page + Movie), `loadLinks` delegasi. |
| `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoExtractors.kt` | Create (git-ignored) | Resolver 3-layer (`player.tokusatsuindo.com` `/x/` -> `/p/` -> `stream.php` probe -> `drive.usercontent` probe -> dynamic API key + `workspacevideo-pa` HLS/MP4/subtitle + fallback). |
| `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/LocalTestServer.kt` | Create (git-ignored) | HTTP mock server berbasis `ServerSocket` lokal (meniru pola `RebahinXR/LocalTestServer.kt`) dengan dukungan header `Content-Range`, `206 Partial Content`, dan `403/429`. |
| `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXRPluginTest.kt` | Create (git-ignored) | Unit test metadata provider, `SecurityHelper` guard, dan utilitas sanitasi teks/URL. |
| `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoFeedTest.kt` | Create (git-ignored) | Unit test `getMainPage`, section beranda, pagination `gmp_page`, `search`, dan `quickSearch`. |
| `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoDetailTest.kt` | Create (git-ignored) | Unit test `load()` untuk Movie, Single Episode -> Smart Series (WP REST API & HTML Fallback), dan Series Page (`ul.lcp_catlist`). |
| `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoPlaybackTest.kt` | Create (git-ignored) | Unit test `loadLinks()` untuk seluruh layer (Layer 1 206, Layer 1 403 -> Layer 2 206, Layer 1 403 + Layer 2 HTML -> Layer 3 HLS/MP4, total failure -> `ErrorLoadingException`, dedup panel). |
| `prebuilts/TokusatsuIndoXR.cs3` | Create (tracked) | Artefak biner rilis hasil `.\gradlew :TokusatsuIndoXR:make`. |
| `prebuilts/prebuilts.json` | Modify (tracked) | Entri katalog `TokusatsuIndoXR` dengan `fileSize` dan `fileHash` SHA-256 aktual. |

---

### Task 1: Scaffolding Modul `TokusatsuIndoXR`, `.gitignore`, `settings.gradle.kts`, `SecurityHelper` Guard, & `LocalTestServer`

**Files:**
- Modify: `.gitignore`
- Modify: `settings.gradle.kts`
- Create: `TokusatsuIndoXR/build.gradle.kts`
- Create: `TokusatsuIndoXR/src/main/AndroidManifest.xml`
- Create: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXRPlugin.kt`
- Create: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXR.kt` (minimal stub)
- Create: `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/LocalTestServer.kt`
- Test: `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXRPluginTest.kt`

**Interfaces:**
- Produces:
  - `TokusatsuIndoXRPlugin : Plugin`
  - `TokusatsuIndoXR(override var mainUrl: String = "https://www.tokusatsuindo.com", private val playerBase: String = "https://player.tokusatsuindo.com", private val driveBase: String = "https://drive.google.com", private val driveUserContentBase: String = "https://drive.usercontent.google.com", private val driveApiBase: String = "https://workspacevideo-pa.googleapis.com") : MainAPI()`
  - `LocalTestServer(handler: (TestHttpRequest) -> TestHttpResponse) : AutoCloseable`

- [ ] **Step 1: Daftarkan `TokusatsuIndoXR` ke `.gitignore` dan `settings.gradle.kts`**

  Di `.gitignore` pada bagian `# Ignore source codes of prebuilt plugins`, tambahkan baris `/TokusatsuIndoXR/`.
  Di `settings.gradle.kts`, tambahkan `"TokusatsuIndoXR"` ke kedua list `disabled` (`if (isCI)` dan `else`).

- [ ] **Step 2: Buat `TokusatsuIndoXR/build.gradle.kts` dan `TokusatsuIndoXR/src/main/AndroidManifest.xml`**

  `TokusatsuIndoXR/build.gradle.kts` menggunakan:
  - `version = 1`
  - `android { namespace = "com.xr3ed.tokusatsuindoxr"; buildFeatures { buildConfig = true }; testOptions { unitTests.all { it.jvmArgs("-Xms64m", "-Xmx256m", "-XX:+UseSerialGC") } }; sourceSets { getByName("main").java.srcDirs("src/main/kotlin", "${project.rootDir}/shared/src/main/kotlin") } }`
  - `cloudstream { language = "id"; description = "TokusatsuIndo — Streaming Kamen Rider, Super Sentai, Ultraman, Garo & Movie Subtitle Indonesia"; authors = listOf("xr3ed"); status = 1; tvTypes = listOf("TvSeries", "Movie", "AsianDrama", "OVA"); isCrossPlatform = false; iconUrl = "https://www.tokusatsuindo.com/wp-content/uploads/2018/12/cropped-233.png" }`
  `AndroidManifest.xml` cukup `<manifest />`.

- [ ] **Step 3: Buat `LocalTestServer.kt` dan failing test `TokusatsuIndoXRPluginTest.kt`**

  `LocalTestServer.kt` membaca request HTTP line + headers dan menulis response dengan dukungan `extraHeaders: Map<String, String> = emptyMap()` (penting untuk `Content-Range` dan status `206 Partial Content` di Task 4).
  `TokusatsuIndoXRPluginTest.kt` memverifikasi:
  ```kotlin
  @RunWith(RobolectricTestRunner::class)
  @Config(sdk = [32], manifest = Config.NONE)
  class TokusatsuIndoXRPluginTest {
      @Test
      fun providerMetadataMatchesSpec() {
          val provider = TokusatsuIndoXR()
          assertEquals("TokusatsuIndoXR", provider.name)
          assertEquals("id", provider.lang)
          assertEquals("https://www.tokusatsuindo.com", provider.mainUrl)
          assertTrue(provider.hasMainPage)
          assertTrue(provider.hasQuickSearch)
          assertTrue(provider.hasDownloadSupport)
          assertTrue(provider.supportedTypes.containsAll(setOf(TvType.TvSeries, TvType.Movie, TvType.AsianDrama, TvType.OVA)))
      }

      @Test
      fun pluginLoadDoesNotCrashWhenSecurityBlocksDummyContext() {
          val context = RuntimeEnvironment.getApplication()
          val plugin = TokusatsuIndoXRPlugin()
          plugin.load(context)
      }
  }
  ```

- [ ] **Step 4: Jalankan unit test dan pastikan gagal (RED)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoXRPluginTest"`
  Expected: FAIL (`Unresolved reference: TokusatsuIndoXR` / `TokusatsuIndoXRPlugin`).

- [ ] **Step 5: Implementasikan `TokusatsuIndoXRPlugin.kt` dan stub minimal `TokusatsuIndoXR.kt`**

  `TokusatsuIndoXRPlugin.load(context)` memanggil `if (!verifyApp(context, BuildConfig.CLONER_SIGNATURE, BuildConfig.BYPASS_PASSWORD)) { registerBlockedProvider(this, "TokusatsuIndoXR"); return }` lalu `registerMainAPI(TokusatsuIndoXR())`.
  Stub `TokusatsuIndoXR` mendefinisikan `name`, `lang`, `mainUrl`, `hasMainPage = true`, `hasQuickSearch = true`, `hasDownloadSupport = true`, dan `supportedTypes`.

- [ ] **Step 6: Jalankan unit test dan pastikan lulus (GREEN)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoXRPluginTest"`
  Expected: PASS (2 tests passed).

- [ ] **Step 7: Commit konfigurasi tracked repo (`.gitignore` & `settings.gradle.kts`)**

  ```powershell
  git add .gitignore settings.gradle.kts
  git commit -m "chore(TokusatsuIndoXR): register gitignore and disabled CI module entry"
  ```

---

### Task 2: Beranda (`mainPage`, `getMainPage`), Pagination `gmp_page`, & Pencarian (`search`, `quickSearch`)

**Files:**
- Modify: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXR.kt`
- Test: `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoFeedTest.kt`

**Interfaces:**
- Consumes: `TokusatsuIndoXR(...)` dan `LocalTestServer` dari Task 1
- Produces:
  - `override val mainPage` (daftar kategori taxonomy resmi)
  - `override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse`
  - `override suspend fun search(query: String, page: Int): SearchResponseList?`
  - `override suspend fun quickSearch(query: String): List<SearchResponse>`
  - `internal fun buildPageUrl(baseUrl: String, page: Int): String`
  - `internal fun parseCards(container: Element, baseUrl: String): List<SearchResponse>`
  - `internal fun inferTvTypeFromTitleAndGenres(title: String, genreSlugs: List<String>): TvType`

- [ ] **Step 1: Tulis failing test `TokusatsuIndoFeedTest.kt`**

  Uji 5 skenario menggunakan `LocalTestServer`:
  1. `getMainPage(1, MainPageRequest("Terbaru", "$baseUrl/", false))`:
     Ketika URL adalah beranda (`/`) pada `page == 1` dan HTML berisi 3 section (`Movie & Special`, `Series Tayang`, `Last Post`) masing-masing berisi `article.gmp-card`, `getMainPage` mengembalikan `HomePageResponse` berisi multi-section `HomePageList` (bila section terdeteksi) atau daftar card lengkap, dan `hasNext == true` bila ada `a.next.page-numbers`.
  2. `getMainPage(2, MainPageRequest("Kamen Rider", "$baseUrl/kamen-rider/", false))`:
     Memastikan request HTTP memanggil `/kamen-rider/?gmp_page=2`, memparsing `article.gmp-card` menjadi `SearchResponse` dengan judul bersih, poster absolut (`https://` atau `baseUrl`), dan URL detail yang benar.
  3. `buildPageUrl` edge cases (Review Focus #4):
     - `buildPageUrl("https://www.tokusatsuindo.com/kamen-rider/", 1)` -> `"https://www.tokusatsuindo.com/kamen-rider/"`
     - `buildPageUrl("https://www.tokusatsuindo.com/kamen-rider/", 2)` -> `"https://www.tokusatsuindo.com/kamen-rider/?gmp_page=2"`
     - `buildPageUrl("https://www.tokusatsuindo.com/?s=kamen+rider", 3)` -> `"https://www.tokusatsuindo.com/?s=kamen+rider&gmp_page=3"`
  4. `search("kamen rider", 2)`:
     Memastikan query ter-encode (`?s=kamen+rider&gmp_page=2`), parsing `.gmp-grid article.gmp-card` berhasil, dan mengembalikan `SearchResponseList` dengan `hasNext` sesuai keberadaan `a.next.page-numbers`.
  5. `quickSearch("gavv")` & `search("   ", 1)`:
     - `quickSearch("gavv")` mengembalikan list non-kosong sama dengan hasil halaman 1 `search("gavv", 1)`.
     - `search("   ", 1)` tidak melempar request HTTP dan mengembalikan list kosong.

- [ ] **Step 2: Jalankan test dan pastikan gagal (RED)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoFeedTest"`
  Expected: FAIL (`NotImplementedError` / `parseCards` belum ada).

- [ ] **Step 3: Implementasikan `mainPage`, `getMainPage`, `search`, `quickSearch`, dan helper parsing card di `TokusatsuIndoXR.kt`**

  Detail implementasi:
  - `mainPage` memakai `mainPageOf(...)` dengan endpoint taxonomy terverifikasi:
    - `"$mainUrl/" to "Terbaru"`
    - `"$mainUrl/kamen-rider/" to "Kamen Rider"`
    - `"$mainUrl/super-sentai/" to "Super Sentai"`
    - `"$mainUrl/ultraman/" to "Ultraman"`
    - `"$mainUrl/garo/" to "Garo"`
    - `"$mainUrl/other-tokusatsu/" to "Other Tokusatsu"`
    - `"$mainUrl/movie/" to "Movie & Special"`
    - `"$mainUrl/movie/movie-kamen-rider/" to "Movie Kamen Rider"`
    - `"$mainUrl/movie/movie-super-sentai/" to "Movie Super Sentai"`
    - `"$mainUrl/movie/movie-ultraman/" to "Movie Ultraman"`
  - `getMainPage`: rewrite host ke `mainUrl` (jika constructor di-override di test), fetch HTML, cek jika halaman adalah beranda (`page == 1` dan memiliki beberapa `section.gmp-section` dengan judul `h2`), bangun `List<HomePageList>` per section (dedup URL antar section opsional, atau per section sesuai tampilan situs); untuk tab kategori atau `page > 1`, ambil seluruh `article.gmp-card` dalam `main` sebagai satu `HomePageList(request.name, items, isHorizontalImages = false)`.
  - `inferTvTypeFromTitleAndGenres`: jika genre mengandung `"movie"` atau judul tidak mengandung `"episode"` / `"eps"` -> `TvType.Movie`; selain itu -> `TvType.TvSeries` (atau `TvType.OVA` jika judul mengandung `"hyper battle"` / `"special"`).
  - Buat helper pembersih judul tampilan opsional atau pertahankan nama seri/episode yang terbaca jelas (jangan menghapus nomor episode pada daftar card `"Last Post"` agar pengguna tahu episode berapa yang rilis).
  - `buildPageUrl(url, page)`: jika `page <= 1` kembalikan `url`; jika `url` sudah mengandung `'?'` tambahkan `&gmp_page=$page`, selain itu tambahkan `?gmp_page=$page` (ganti `gmp_page=\d+` jika sudah ada).

- [ ] **Step 4: Jalankan test dan pastikan lulus (GREEN)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoFeedTest"`
  Expected: PASS (5 tests passed).

---

### Task 3: Detail Parser (`load`), Smart Series Resolution, & Pembersihan Data

**Files:**
- Create: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoModels.kt`
- Modify: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXR.kt`
- Test: `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoDetailTest.kt`

**Interfaces:**
- Consumes: `TokusatsuIndoXR`, `parseCards` dari Task 2
- Produces:
  - `data class WpCategoryDto(val id: Int = 0, val name: String = "", val slug: String = "", val count: Int = 0, val description: String = "")`
  - `data class WpPostDto(val id: Int = 0, val date: String? = null, val link: String = "", val title: WpRenderedText? = null)`
  - `data class EpisodeLoadData(val postUrl: String, val title: String)`
  - `override suspend fun load(url: String): LoadResponse?`
  - `internal fun extractSeriesCategory(doc: Document): Pair<String, String>?` (mengembalikan `slug to categoryUrl`)
  - `internal fun extractEpisodeNumber(title: String): Int?`
  - `internal fun cleanDisplayTitle(rawTitle: String, isSeries: Boolean): String`
  - `internal fun sanitizePlot(raw: String?): String?`

- [ ] **Step 1: Tulis failing test `TokusatsuIndoDetailTest.kt`**

  Uji 6 skenario menggunakan `LocalTestServer`:
  1. **Episode Post -> Smart Series Resolution via WP REST API:**
     Membuka post episode `/kamen-rider-my-th-episode-14-sub-indonesia/` yang memiliki `.gmp-detail__genres` berisi `kamen rider`, `Kamen Rider My-Th` (`/kamen-rider/kamen-rider-my-th/`), `sub indonesia`, serta `nav.gmp-next-episode`.
     Server mock melayani `/wp-json/wp/v2/categories?slug=kamen-rider-my-th...` (`id = 8880`) dan `/wp-json/wp/v2/posts?categories=8880&per_page=100&page=1...` (mengembalikan episode 14, 13, 1, plus 1 item `"Hyper Battle Video"`).
     Verifikasi:
     - Hasil adalah `TvSeriesLoadResponse`;
     - Judul seri bersih (`"Kamen Rider My-Th"`, tanpa `"Episode 14 Sub Indonesia"`);
     - Tahun (`2026`), rating (`8.5`), poster, dan rekomendasi dari `section.gmp-recommendations` terisi;
     - Daftar episode berjumlah 4 dan **terurut menaik** (`Episode 1`, `Episode 13`, `Episode 14`, lalu `Hyper Battle Video`), dengan `Episode.data` berisi JSON `EpisodeLoadData` atau URL post yang valid untuk `loadLinks()`.
  2. **Smart Series Resolution Fallback ke HTML Arsip saat WP REST API gagal (Review Focus #5):**
     Server mock mengembalikan `500` untuk `/wp-json/...`, tetapi mengembalikan halaman arsip `/kamen-rider/kamen-rider-my-th/` berisi `article.gmp-card` halaman 1 & `?gmp_page=2`.
     Verifikasi `load()` tidak crash, fallback memparsing seluruh card arsip menjadi `TvSeriesLoadResponse` dengan episode terurut.
  3. **Movie Post:**
     Membuka `/forticus-stream-the-heirs-to-their-favorite-hero-sub-indonesia/` dengan genre `movie & special` dan tanpa subkategori seri -> mengembalikan `MovieLoadResponse` dengan `dataUrl` mengarah ke URL post agar `loadLinks()` langsung memutar film.
  4. **Halaman Seri WordPress Page (`ul.lcp_catlist`, Review Focus #6):**
     Membuka `/kamen-rider-2/kamen-rider-gavv/` yang memiliki `.gmp-page-content`, poster, sinopsis `<p>`, tag `<script>` popunder & `aside.gmp-ad-slot`, serta `ul.lcp_catlist li a` (50 episode dari ep 50 ke ep 1 + movie spin-off).
     Verifikasi:
     - Hasil adalah `TvSeriesLoadResponse`;
     - Sinopsis terbaca bersih **tanpa** script/iklan popunder;
     - Episode diurutkan menaik (1 -> 50 -> special/movie).
  5. **Sanitasi `sfe.ad` & thumbnail poster:**
     Memastikan link `sfe.ad` di `.gmp-player-resources` tidak pernah masuk ke data episode ataupun metadata lainnya.
  6. **Ekstraksi Nomor Episode & Pembersihan Judul:**
     Uji langsung `extractEpisodeNumber(...)` pada `"kamen rider kuuga episode 50 sub indonesia tamat"` -> `50`, `"Episode 01"` -> `1`, `"Special Chapter"` -> `null`, serta `cleanDisplayTitle(...)` menghapus suffix `"episode 14 sub indonesia"` / `"sub indo"` secara bersih.

- [ ] **Step 2: Jalankan test dan pastikan gagal (RED)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoDetailTest"`
  Expected: FAIL (`load()` / helper belum diimplementasikan).

- [ ] **Step 3: Implementasikan DTO di `TokusatsuIndoModels.kt` dan logika `load()` di `TokusatsuIndoXR.kt`**

  Detail implementasi:
  - **Deteksi Tipe Halaman pada `load(url)`:**
    1. Jika dokumen memiliki `.gmp-detail` (Post Detail Episode atau Movie):
       - Parse judul `h1`, poster `img.gmp-detail__poster` (fallback `meta[property="og:image"]`), tahun (`\b(19|20)\d{2}\b` di `.gmp-detail__meta`), rating (`★\s*([\d.]+)` di `.gmp-detail__meta`), genre links (`.gmp-detail__genres a`), sinopsis (`meta[property="og:description"]` dibersihkan dari template SEO jika ada), rekomendasi (`section.gmp-recommendations article.gmp-card`).
       - Cek subkategori seri melalui `extractSeriesCategory(doc)`:
         Abaikan slug induk/bahasa (`kamen-rider`, `super-sentai`, `ultraman`, `garo`, `other-tokusatsu`, `movie`, `movie-kamen-rider`, `movie-super-sentai`, `movie-ultraman`, `movie-other`, `sub-indonesia`, `sub-english`, `uncategorized`).
         Jika ditemukan slug subkategori seri spesifik (path minimal 2 segmen seperti `/kamen-rider/kamen-rider-my-th/` atau slug bukan induk) **DAN** konten tidak murni single-movie tanpa saudara episode:
         - Jalankan **WP REST API Fast Path**: `GET {mainUrl}/wp-json/wp/v2/categories?slug={slug}&_fields=id,name,count,description` -> jika mendapat `id > 0`, ambil `posts?categories={id}&per_page=100&page=1..N` (maksimal batas aman mis. 5 halaman = 500 episode) secara paralel/sekuensial.
         - Jika WP REST API gagal atau kosong, jalankan **HTML Archive Fallback**: fetch `{subcatUrl}` + `?gmp_page=2..N` (maksimal 10 halaman) dan kumpulkan `article.gmp-card`.
         - Pastikan post saat ini tetap masuk daftar episode bila belum tercantum di arsip.
         - Urutkan episode menaik berdasarkan `(extractEpisodeNumber(title) ?: Int.MAX_VALUE)` lalu urutan tanggal/kronologis (`date` WP API atau posisi reverse HTML) -> kembalikan `newTvSeriesLoadResponse(...)`.
       - Jika **Movie** (genre hanya kategori induk / `movie` dan tidak ada subkategori seri, atau arsip hanya berisi 1 item yang sama dengan URL saat ini): kembalikan `newMovieLoadResponse(cleanTitle, postUrl, TvType.Movie, EpisodeLoadData(postUrl, cleanTitle).toJson())`.
    2. Jika dokumen memiliki `.gmp-page-content` dan `ul.lcp_catlist li a` (Halaman Seri WordPress Page seperti `/kamen-rider-2/kamen-rider-gavv/`):
       - Hapus `aside`, `script`, `style`, `noscript` sebelum mengambil poster (`img`) dan sinopsis (`<p>` pertama yang bermakna).
       - Parse seluruh `ul.lcp_catlist li a` (reverse lalu urutkan berdasarkan `extractEpisodeNumber`), kembalikan `newTvSeriesLoadResponse(...)`.
    3. Jika dokumen memiliki `.gmp-page-content` dan `.pt-cv-content-item` (mis. `/movie-special/`): kembalikan `MovieLoadResponse` atau fallback aman tanpa crash.

- [ ] **Step 4: Jalankan test dan pastikan lulus (GREEN)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoDetailTest"`
  Expected: PASS (6 tests passed).

---

### Task 4: Ekstraktor Video 3-Layer (`TokusatsuIndoExtractors.kt`) & `loadLinks()`

**Files:**
- Modify: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoModels.kt` (tambah DTO `PlayerTokenPayload`, `IframeSourceDto`, `WorkspacePlaybackResponse`, `HouseBrandResponse`)
- Create: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoExtractors.kt`
- Modify: `TokusatsuIndoXR/src/main/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoXR.kt` (implement `loadLinks`)
- Test: `TokusatsuIndoXR/src/test/kotlin/com/xr3ed/tokusatsuindoxr/TokusatsuIndoPlaybackTest.kt`

**Interfaces:**
- Consumes: `TokusatsuIndoXR` base URLs, `EpisodeLoadData`, `LocalTestServer`
- Produces:
  - `class TokusatsuIndoExtractor(private val client: OkHttpClient, private val playerBase: String, private val driveBase: String, private val driveUserContentBase: String, private val driveApiBase: String)`
  - `suspend fun resolvePostLinks(postUrl: String, postHtml: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean`
  - `internal fun decodePlayerEmbeds(doc: Document): List<DecodedEmbed>` (mengembalikan daftar unik `(tabLabel, embedHtml, iframeUrls)`)
  - `internal fun extractDriveFileId(url: String): String?`
  - `internal fun extractWorkspaceApiKey(previewHtml: String): String?`

- [ ] **Step 1: Tulis failing test `TokusatsuIndoPlaybackTest.kt`**

  Uji 6 skenario menggunakan `LocalTestServer`:
  1. **Base64 Decode & Deduplikasi Panel Player (Review Focus #1):**
     Halaman post memiliki `Player 1` (`data-player-tab="0"`) dan `Player 2` (`data-player-tab="1"`) dengan atribut `data-embed` Base64 yang sama persis (`https://player.tokusatsuindo.com/x/?t=abc`).
     Verifikasi server mock `/x/` hanya dipanggil **1 kali**, dan tidak ada duplikat `ExtractorLink`.
  2. **Layer 1 (`stream.php`) Sukses 206 Video Stream:**
     `/x/` -> `#internalPlayerFrame[data-src]` -> `/p/` -> `#proxySource[data-src]` (`/stream.php?t=...`).
     Server mock `/stream.php` merespons `206 Partial Content` dengan `Content-Type: video/mp4` (atau `video/x-matroska`) dan memverifikasi request membawa header `Referer` ke halaman `/p/` dan `Range: bytes=0-1023`.
     Verifikasi link `ExtractorLinkType.VIDEO` di-emit dengan `Referer` header dan `Quality = Qualities.Unknown` atau label `"Stream Proxy (Original)"`.
  3. **Layer 1 403 `downloadQuotaExceeded` -> Layer 2 (`drive.usercontent`) 206 MP4:**
     `/stream.php` merespons `403 Forbidden` (`Content-Type: application/json`, body `downloadQuotaExceeded`), sedangkan `/download?id=FILE_1...` di `driveUserContentBase` merespons `206 Partial Content` (`Content-Type: video/mp4`).
     Verifikasi link `stream.php` **tidak** di-emit, dan link `drive.usercontent` (`ExtractorLinkType.VIDEO`) **di-emit**.
  4. **Layer 1 403 + Layer 2 HTML Locked -> Layer 3 (`workspacevideo-pa`) HLS + MP4 + Subtitle (Review Focus #2):**
     `/stream.php` merespons `403 application/json`, `/download` merespons `200 text/html` ("Can't download file"), lalu extractor mengambil halaman `/file/d/FILE_1/preview` yang berisi `"AIzaSyTestDynamicKey1234567890123456789","https://workspacevideo-pa.googleapis.com"`, kemudian memanggil `/v1/drive/media/FILE_1/playback?key=AIzaSyTestDynamicKey1234567890123456789` (header `Referer` & `Origin` ke `driveBase`) yang mengembalikan JSON berisi `hlsManifestUrl`, `serializedHouseBrandPlayerResponse` (`itag 22` 720p & `itag 18` 360p), serta `timedTextDetails` (1 track subtitle).
     Verifikasi:
     - API key diambil dinamis dari HTML `/preview` (memanggil endpoint `/preview`);
     - `ExtractorLink` HLS (`hlsManifestUrl` atau playlist hasil parse) + MP4 `720p` + MP4 `360p` di-emit dengan `Referer` & `Origin`;
     - `SubtitleFile` di-emit jika track tersedia;
     - Tidak ada link HTML/JSON 403 atau `sfe.ad` yang ikut di-emit.
  5. **Multi-Source Failover (`Source 1` 429 -> `Source 2` 200 OK):**
     `iframeSources` berisi `Source 1` (`ID1`) dan `Source 2` (`ID2`). `ID1` mengembalikan `429 RESOURCE_EXHAUSTED` di `workspacevideo-pa`, lalu extractor otomatis mencoba `ID2` yang berhasil `200 OK` dan meng-emit link `ID2`.
  6. **Total Failure Melempar `ErrorLoadingException` (Review Focus #3):**
     Semua layer (Layer 1 `403`, Layer 2 `text/html`, Layer 3 `429`) gagal pada semua `fileId`, dan tidak ada host eksternal valid.
     Verifikasi `loadLinks()` melempar `ErrorLoadingException` dan `callback` dipanggil **0 kali**.

- [ ] **Step 2: Jalankan test dan pastikan gagal (RED)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoPlaybackTest"`
  Expected: FAIL (`TokusatsuIndoExtractor` / `loadLinks` belum ada).

- [ ] **Step 3: Implementasikan `TokusatsuIndoExtractors.kt` dan hubungkan `TokusatsuIndoXR.loadLinks()`**

  Detail implementasi kunci:
  - Parse `data` di `loadLinks(data, isCasting, subtitleCallback, callback)`:
    - Jika diawali `{`, decode JSON `EpisodeLoadData.postUrl`; jika URL biasa, gunakan langsung sebagai `postUrl`.
  - Rewrite host pada URL `/x/`, `/p/`, `stream.php`, `drive.google.com` hanya bila constructor memakai custom base (untuk testing `LocalTestServer`), dengan helper `rewriteEndpointBase(url, originalHost, injectedBase)`.
  - **Penting untuk `stream.php`:** Saat memprobe `stream.php`, **jangan** paksa mengirim cookie `GDPLAYERSESSID` (observasi live membuktikan request dengan `User-Agent` + `Referer: $pUrl` tanpa cookie berhasil `206` pada file non-quota, sedangkan session cookie tertentu kadang ditolak `403`). Selalu periksa `response.code in 200..206` dan `contentType` diawali `video/` atau `application/octet-stream` (tolak `json` / `html` / `text`).
  - **Penting untuk `drive.usercontent`:** Periksa `response.code in 200..206` dan `contentType` diawali `video/` (tolak `text/html`). Gunakan `close()` pada `Response` OkHttp setelah membaca header probe agar koneksi tidak bocor.
  - **Penting untuk `workspacevideo-pa`:**
    - Regex API key dinamis: `Regex(""""(AIza[0-9A-Za-z_-]{35})"\s*,\s*"https://workspacevideo-pa\.googleapis\.com"""")` (fallback bila URL API di-inject: `Regex(""""(AIza[0-9A-Za-z_-]{35})"\s*,\s*"https?://[^"]*workspacevideo-pa[^"]*"""")`).
    - Cache `volatile var cachedWorkspaceApiKey: String?` di companion/instance agar tidak berulang-ulang mengambil halaman `/preview` jika kunci sudah didapat; jika `workspacevideo-pa` mengembalikan `400`/`403` invalid key, invalidasi cache dan fetch ulang `/preview`.
    - Untuk `hlsManifestUrl`: gunakan `M3u8Helper.generateM3u8(sourceName, hlsUrl, referer = "$driveBase/", headers = driveHeaders)` di dalam blok `runCatching`, atau fallback `newExtractorLink(..., type = ExtractorLinkType.M3U8)` jika manifest tidak dapat di-parse lokal agar tetap aman di unit test maupun runtime.
    - Untuk `serializedHouseBrandPlayerResponse.streamingData.formats`: petakan `itag` / `height` ke `Qualities` (`1080 -> Qualities.P1080.value`, `720 -> Qualities.P720.value`, `480 -> Qualities.P480.value`, `360 -> Qualities.P360.value`), emit sebagai `ExtractorLinkType.VIDEO` dengan `Referer: "$driveBase/"`.
  - **Guard akhir:** Hitung `emittedCount`. Jika `emittedCount == 0`, lempar `ErrorLoadingException("Tidak ada server video yang tersedia atau seluruh kuota Google Drive sedang penuh.")`.

- [ ] **Step 4: Jalankan test dan pastikan lulus (GREEN)**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest --tests "com.xr3ed.tokusatsuindoxr.TokusatsuIndoPlaybackTest"`
  Expected: PASS (6 tests passed).

---

### Task 5: Verifikasi Penuh, Build `.cs3`, Update `prebuilts/`, & Checklist Rilis

**Files:**
- Create/Update (tracked): `prebuilts/TokusatsuIndoXR.cs3`
- Modify (tracked): `prebuilts/prebuilts.json`

**Interfaces:**
- Consumes: Seluruh modul `TokusatsuIndoXR` (`:TokusatsuIndoXR:testDebugUnitTest` dan `:TokusatsuIndoXR:make`)

- [ ] **Step 1: Jalankan seluruh unit test suite `TokusatsuIndoXR`**

  Run: `.\gradlew :TokusatsuIndoXR:testDebugUnitTest`
  Expected: `BUILD SUCCESSFUL` dengan seluruh test di `TokusatsuIndoXRPluginTest`, `TokusatsuIndoFeedTest`, `TokusatsuIndoDetailTest`, dan `TokusatsuIndoPlaybackTest` berstatus PASS (0 failed, 0 skipped).

- [ ] **Step 2: Build artefak `.cs3` secara lokal**

  Run: `.\gradlew :TokusatsuIndoXR:make`
  Expected: `BUILD SUCCESSFUL` dan menghasilkan `TokusatsuIndoXR/build/TokusatsuIndoXR.cs3` serta `TokusatsuIndoXR/build/plugin-entry.json`.

- [ ] **Step 3: Salin `.cs3` ke `prebuilts/TokusatsuIndoXR.cs3` dan perbarui `prebuilts/prebuilts.json`**

  1. Salin `TokusatsuIndoXR/build/TokusatsuIndoXR.cs3` ke `prebuilts/TokusatsuIndoXR.cs3`.
  2. Hitung `fileSize` (byte aktual) dan `fileHash` (`sha256-<hex lowercase>`) dari `prebuilts/TokusatsuIndoXR.cs3` (mis. via PowerShell `Get-FileHash -Algorithm SHA256 prebuilts\TokusatsuIndoXR.cs3`).
  3. Tambahkan entri `TokusatsuIndoXR` ke `prebuilts/prebuilts.json` sesuai format `plugin-entry.json` dan entri lain di `prebuilts.json`:
     - `name`: `"TokusatsuIndoXR"`
     - `internalName`: `"TokusatsuIndoXR"`
     - `url`: `"https://raw.githubusercontent.com/xr3ed/M3U-Playlist-Player-Repo-for-Cloudstream/builds/TokusatsuIndoXR.cs3"`
     - `version`: `1`
     - `description`: `"TokusatsuIndo — Streaming Kamen Rider, Super Sentai, Ultraman, Garo & Movie Subtitle Indonesia"`
     - `authors`: `["xr3ed"]`
     - `tvTypes`: `["TvSeries", "Movie", "AsianDrama", "OVA"]`
     - `iconUrl`: `"https://www.tokusatsuindo.com/wp-content/uploads/2018/12/cropped-233.png"`
     - `apiVersion`: `1`
     - `status`: `1`
     - `language`: `"id"`
     - `repositoryUrl`: `"https://github.com/xr3ed/M3U-Playlist-Player-Repo-for-Cloudstream"`
     - `fileSize` & `fileHash` sesuai hasil perhitungan aktual langkah 2.

- [ ] **Step 4: Validasi integritas `prebuilts/prebuilts.json` dan kebersihan `git status`**

  Run:
  - Validasi JSON `prebuilts/prebuilts.json` via Python (`json.load`) dan pastikan `fileSize` + `fileHash` `prebuilts/TokusatsuIndoXR.cs3` cocok persis.
  - Jalankan `git status --short`: pastikan folder `TokusatsuIndoXR/` **ter-ignore** (tidak muncul sebagai untracked/modified) dan hanya file yang diizinkan yang berubah.

- [ ] **Step 5: Jalankan Live Smoke Check (opsional/terpisah jika jaringan tersedia) & isi Laporan Validasi**

  Catat status secara jujur sesuai `docs/NEW_PROVIDER_GUIDE.md`:
  ```text
  Source: TokusatsuIndoXR (https://www.tokusatsuindo.com)
  Initial version: 1
  Kotlin syntax sanity: OK / failed / not checked
  Gradle unit tests (:TokusatsuIndoXR:testDebugUnitTest): PASS / failed
  Gradle build lokal (:TokusatsuIndoXR:make): SUCCESS / failed
  Homepage category cards: proven / not proven
  Search: proven / not proven
  Load detail/episode: proven / not proven
  Playback callback link > 0: proven / not proven (Playback belum terbukti di runtime/device, tetapi resolver sudah disesuaikan dengan evidence source.)
  ```

- [ ] **Step 6: Commit rilis prebuilt & metadata repo**

  ```powershell
  git add .gitignore settings.gradle.kts prebuilts/TokusatsuIndoXR.cs3 prebuilts/prebuilts.json
  git commit -m "feat(TokusatsuIndoXR): release v1 prebuilt plugin with 3-layer player resolver and SecurityHelper"
  ```
