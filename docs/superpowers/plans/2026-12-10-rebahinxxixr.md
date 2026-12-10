# RebahinXXiXR Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Membangun modul plugin Cloudstream standalone `RebahinXXiXR` untuk `https://rebahinxxi3.mom/` lengkap dengan `SecurityHelper`, `CloudflareKiller`, dekoder native `_juicycodes(...)`, `AbyssExtractor`, TMDb opsional (`BuildConfig.XSTREAM_TMDB_API`), unit test Robolectric + `HttpServer`, dan rilis prebuilt `prebuilts/RebahinXXiXR.cs3` + `prebuilts/prebuilts.json`.

**Architecture:** Modul lokal `RebahinXXiXR/` berbagi `shared/src/main/kotlin` (`SecurityHelper.kt`) dan memakai konstruktor `RebahinXXiXR(override var mainUrl: String = "https://rebahinxxi3.mom", private val enableCloudflareKiller: Boolean = true, private val tmdbApiBase: String = "https://api.themoviedb.org/3")` agar unit test dapat menjalankan seluruh alur (`getMainPage`, `search`, `load`, `loadLinks`) terhadap `com.sun.net.httpserver.HttpServer` lokal tanpa bergantung jaringan live. Source `RebahinXXiXR/` di-ignore di `.gitignore` dan masuk `disabled` di `settings.gradle.kts`, sedangkan artifact `.cs3` dan entri `prebuilts/prebuilts.json` disiapkan untuk pipeline prebuilt-only CI.

**Tech Stack:** Kotlin, Cloudstream3 (`com.lagradost:cloudstream3:pre-release`), `CloudflareKiller`, Jsoup, Jackson / `org.json`, JUnit 4 + Robolectric 4.11.1, JDK `HttpServer`, Gradle (`.\gradlew :RebahinXXiXR:make`).

**Spec:** [2026-12-10-rebahinxxixr-design.md](file:///e:/proyyek/cloudsterm/M3U-Playlist-Player-Repo-for-Cloudstream/docs/superpowers/specs/2026-12-10-rebahinxxixr-design.md)

## Global Constraints
- Nama plugin & `internalName`: `RebahinXXiXR`, `namespace = "com.xr3ed.rebahinxxixr"`, `authors = listOf("xr3ed")`, `language = "id"`, `status = 1`, `version = 1`.
- Wajib memanggil `verifyApp(context, BuildConfig.CLONER_SIGNATURE, BuildConfig.BYPASS_PASSWORD)` dan `registerBlockedProvider(this, "RebahinXXiXR")` di `RebahinXXiXRPlugin.load(context)`.
- Dilarang hardcoded secret/API key sebagai fallback; `XSTREAM_TMDB_API` hanya dibaca dari `BuildConfig.XSTREAM_TMDB_API` (jika kosong, fallback murni ke metadata HTML).
- Source `RebahinXXiXR/` tidak boleh ter-track Git (`/RebahinXXiXR/` wajib di `.gitignore`, `"RebahinXXiXR"` wajib di `disabled` pada `settings.gradle.kts`).
- Request ke `*.groovy.monster` wajib membawa `User-Agent` dan `Accept-Language` yang identik dengan request HTML embed serta `Referer: <origin-embed>/`.
- Konten dewasa (`/genre/adult/` / tag adult) wajib difilter; modal `#dlm` dan `#subl` diabaikan.

## Review Focus
- Kartu `.ml-item` pada halaman series memakai `img[data-original]` dengan `src=""` sedangkan film memakai `img[src]` serta path relatif `/wp-content/...` pada `og:image` — parser harus memprioritaskan `data-original` lalu `src` dan menormalkan URL relatif lewat `fixUrl`.
- Nilai Base64 pada `data-iframe` bisa memiliki trailing space setelah didekode (misal `...QkphICA=`) — hasil decode wajib di-`.trim()` sebelum diteruskan ke `loadExtractor`/extractor internal.
- Halaman `/watch` series mengulang tombol `.btn-eps` per server (`Ep 1` muncul dua kali untuk server berbeda) — parser wajib mengelompokkan berdasarkan nomor episode, mengekstrak `season` dari judul/URL series, dan menyimpan seluruh server embed dalam JSON payload per episode tanpa menggabungkan episode berbeda.
- Pemanggilan `_juicycodes("..." + "...")` di HTML embed memecah string panjang dengan operator `+` — ekstraktor wajib menggabungkan seluruh string literal di dalam panggilan `_juicycodes(...)` dan menjaga konsistensi header `User-Agent`, `Accept-Language`, `Referer` sampai `ExtractorLink.headers`.
- Ketika `BuildConfig.XSTREAM_TMDB_API` kosong atau query TMDb gagal/timeout, `load()` tetap harus mengembalikan `MovieLoadResponse`/`TvSeriesLoadResponse` lengkap dari metadata HTML situs tanpa melempar exception.

---

### Task 1: Scaffolding Modul `RebahinXXiXR`, `.gitignore`, `settings.gradle.kts`, & `SecurityHelper` Guard

**Files:**
- Create: `RebahinXXiXR/build.gradle.kts`
- Create: `RebahinXXiXR/src/main/AndroidManifest.xml`
- Create: `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXRPlugin.kt`
- Create: `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXR.kt` (minimal stub)
- Create: `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinExtractors.kt` (minimal stub)
- Modify: `.gitignore`
- Modify: `settings.gradle.kts`
- Test: `RebahinXXiXR/src/test/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXRPluginTest.kt`

**Interfaces:**
- Produces:
  - `RebahinXXiXRPlugin : Plugin`
  - `RebahinXXiXR(override var mainUrl: String = "https://rebahinxxi3.mom", private val enableCloudflareKiller: Boolean = true, private val tmdbApiBase: String = "https://api.themoviedb.org/3") : MainAPI()`
  - `JuicyCodesExtractor`, `JuicyCodes178Extractor`, `JuicyCodes199Extractor`, `AbyssExtractor`, `AbyssPlayerExtractor`, `AbyssToExtractor`, `AbyssCdnExtractor`, `HydraxNetExtractor`, `HydraxTopExtractor`

- [ ] **Step 1: Daftarkan `/RebahinXXiXR/` di `.gitignore` dan `"RebahinXXiXR"` di `settings.gradle.kts`**

Tambahkan `/RebahinXXiXR/` pada bagian `# Ignore source codes of prebuilt plugins` di `.gitignore`, dan tambahkan `"RebahinXXiXR"` ke list `disabled` di kedua cabang (`isCI` dan `else`) di `settings.gradle.kts` sehingga `.\gradlew :RebahinXXiXR:...` tetap bisa berjalan lokal.

- [ ] **Step 2: Buat `RebahinXXiXR/build.gradle.kts` dan `RebahinXXiXR/src/main/AndroidManifest.xml`**

- `build.gradle.kts`: `version = 1`, `android { namespace = "com.xr3ed.rebahinxxixr"; buildFeatures { buildConfig = true }; sourceSets { getByName("main").java.srcDirs("src/main/kotlin", "${project.rootDir}/shared/src/main/kotlin") } }`, `cloudstream { language = "id"; authors = listOf("xr3ed"); description = "RebahinXXiXR — Streaming Film & Series Subtitle Indonesia dari rebahinxxi3.mom."; status = 1; tvTypes = listOf("Movie", "TvSeries", "AsianDrama"); iconUrl = "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://rebahinxxi3.mom&size=%size%" }`.
- `AndroidManifest.xml`: `<manifest />`.

- [ ] **Step 3: Tulis unit test yang gagal `RebahinXXiXR/src/test/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXRPluginTest.kt`**

Verifikasi metadata `RebahinXXiXR()` (`name == "RebahinXXiXR"`, `lang == "id"`, `mainUrl == "https://rebahinxxi3.mom"`, `hasMainPage`, `hasQuickSearch`, `hasDownloadSupport`, `supportedTypes` mencakup `Movie`, `TvSeries`, `AsianDrama`) dan `RebahinXXiXRPlugin().load(context)` aman pada context dummy.

- [ ] **Step 4: Jalankan test untuk memastikan gagal**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinXXiXRPluginTest"`
Expected: FAIL (kelas `RebahinXXiXRPlugin` / `RebahinXXiXR` belum ada).

- [ ] **Step 5: Implementasi `RebahinXXiXRPlugin.kt`, stub `RebahinXXiXR.kt`, dan stub extractor di `RebahinExtractors.kt`**

`RebahinXXiXRPlugin.load(context)` memeriksa `verifyApp(context, BuildConfig.CLONER_SIGNATURE, BuildConfig.BYPASS_PASSWORD)` -> jika false panggil `registerBlockedProvider(this, "RebahinXXiXR")` dan return; jika true daftarkan `RebahinXXiXR()` dan seluruh `ExtractorApi`.

- [ ] **Step 6: Jalankan test untuk memastikan lolos**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinXXiXRPluginTest"`
Expected: PASS (2 tests passed).

---

### Task 2: Native JuicyCodes Decoder & Abyss Extractors (`RebahinExtractors.kt`)

**Files:**
- Modify: `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinExtractors.kt`
- Test: `RebahinXXiXR/src/test/kotlin/com/xr3ed/rebahinxxixr/RebahinExtractorsTest.kt`

**Interfaces:**
- Consumes: `RebahinExtractors.kt` stub dari Task 1
- Produces:
  - `object JuicyCodesDecoder { fun decodeScript(html: String): String?; fun extractConfigJson(html: String): JSONObject? }`
  - `open class JuicyCodesExtractor : ExtractorApi()` (`getUrl` dengan konsistensi header `User-Agent`, `Accept-Language`, `Referer`)
  - `class JuicyCodes178Extractor : JuicyCodesExtractor()` (`mainUrl = "https://178.211.139.171"`)
  - `class JuicyCodes199Extractor : JuicyCodesExtractor()` (`mainUrl = "https://199.87.210.226"`)
  - `open class AbyssExtractor : ExtractorApi()` + `AbyssPlayerExtractor` (`https://player.abyssplayer.com`), `AbyssToExtractor`, `AbyssCdnExtractor`, `HydraxNetExtractor`, `HydraxTopExtractor`

- [ ] **Step 1: Tulis unit test yang gagal `RebahinExtractorsTest.kt`**

Uji:
1. `JuicyCodesDecoder.extractConfigJson(html)` dengan payload `_juicycodes("..."+"...")` multi-literal: menghasilkan `sources.file` `.m3u8` dan `sources.labels` secara tepat tanpa Rhino/WebView.
2. `JuicyCodesDecoder.decodeScript` mengembalikan `null` dengan aman untuk input invalid/kosong.
3. `JuicyCodesExtractor.getUrl` terhadap mock `HttpServer`: memeriksa bahwa request ke halaman embed mengirim `Referer` + `Accept-Language` + `User-Agent`, dan `ExtractorLink` yang di-emit ke `callback` membawa `url` `.m3u8`, `type = ExtractorLinkType.M3U8`, serta `headers["User-Agent"]`, `headers["Accept-Language"]`, dan `headers["Referer"]` yang **identik** dengan request embed.
4. `AbyssExtractor.getUrl` terhadap mock `HttpServer`: mendekode `const datas = "..."` (AES-CTR dari `$userId:$slug:$md5Id`) dan meng-emit `ExtractorLink` MP4 dengan kualitas dari `label` serta melewatkan codec `av1`.

- [ ] **Step 2: Jalankan test untuk memastikan gagal**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinExtractorsTest"`
Expected: FAIL (`JuicyCodesDecoder` belum diimplementasi).

- [ ] **Step 3: Implementasi `JuicyCodesDecoder`, `JuicyCodesExtractor`, dan `AbyssExtractor` di `RebahinExtractors.kt`**

- `JuicyCodesDecoder`: ekstrak blok argumen `_juicycodes(...)`, gabungkan string literal `"..."`, ambil 3 char terakhir sebagai `salt` (`(ch.code - 100)` per digit), Base64 URL-safe decode sisanya (`_` -> `+`, `-` -> `/`, padding `=`), petakan indeks `['`', '%', '-', '+', '*', '$', '!', '_', '^', '=']`, pecah 4 digit -> `((chunk % 1000) - salt).toChar()`, lalu parse JSON `var config = ({...});`.
- `JuicyCodesExtractor`: definisikan konstanta `EMBED_USER_AGENT = USER_AGENT` dan `EMBED_ACCEPT_LANGUAGE = "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7"`; gunakan keduanya pada request `app.get(url, ...)` dan set ke `ExtractorLink.headers` bersama `"Referer" to "$embedOrigin/"` dan `"Origin" to embedOrigin`.
- `AbyssExtractor`: dekripsi AES-CTR `const datas` (gunakan `java.security.MessageDigest` + `javax.crypto.Cipher`) seperti di `GudangFilmXR/Extractors.kt`.

- [ ] **Step 4: Jalankan test untuk memastikan lolos**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinExtractorsTest"`
Expected: PASS (4 tests passed).

---

### Task 3: Listing (`getMainPage` & `search`) di `RebahinXXiXR.kt`

**Files:**
- Modify: `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXR.kt`
- Test: `RebahinXXiXR/src/test/kotlin/com/xr3ed/rebahinxxixr/RebahinFeedTest.kt`

**Interfaces:**
- Consumes: `RebahinXXiXR` constructor & `CloudflareKiller` wrapper
- Produces: `mainPage`, `getMainPage(page, request): HomePageResponse`, `search(query): List<SearchResponse>`, `quickSearch(query): List<SearchResponse>`, helper `parseListingCards(document: Document, baseUrl: String): List<SearchResponse>`

- [ ] **Step 1: Tulis unit test yang gagal `RebahinFeedTest.kt`**

Uji memakai `HttpServer` lokal:
1. `getMainPage` pada `/movies/` page 1 dan page 2 (`/movies/page/2/`): memparsing `.ml-item` film (`MovieSearchResponse`), membaca `src` maupun `data-original`, menormalkan URL relatif poster, mengekstrak `quality` (`HD`/`BLU`/`FHD`) dan `year`, serta mendeteksi `hasNext = true` saat ada link `Next Page` di `ul.pagination`.
2. `getMainPage` pada `/series/` / `/genre/drama-korea/`: memparsing `.ml-item` yang memiliki `.mli-eps` dan `img[data-original]` (`src=""`) menjadi `TvSeriesSearchResponse` dengan poster valid.
3. `search("stranger things")`: memanggil `/?s=stranger+things` (URL-encoded), mengembalikan hasil campuran Movie dan Series, dan memfilter item adult/NSFW.
4. `quickSearch("avengers")` mengembalikan hasil sama dengan `search("avengers")`.

- [ ] **Step 2: Jalankan test untuk memastikan gagal**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinFeedTest"`
Expected: FAIL (`getMainPage` / `search` masih stub).

- [ ] **Step 3: Implementasi `mainPage`, `getMainPage`, `search`, `quickSearch`, `fetchDocument`, dan `parseListingCards` di `RebahinXXiXR.kt`**

- Daftarkan kategori real situs di `mainPageOf`: `/movies/`, `/series/`, `/genre/drama-korea/`, `/genre/drama-china/`, `/genre/drama-jepang/`, `/genre/westseries/`, `/genre/thailand-series/`, `/genre/series-indonesia/`, `/genre/animation/`, `/genre/action/`, `/genre/horror/`, `/genre/romance/`, `/genre/comedy/`, `/genre/thriller/`, `/genre/crime/`, `/genre/mystery/`, `/genre/adventure/`, `/genre/war/`.
- Pastikan `pageUrl` menyisipkan `/page/$page/` sebelum `?query` untuk `page > 1`.
- Gunakan `cfKiller` (lazy `CloudflareKiller()`) hanya ketika `enableCloudflareKiller == true` dan host termasuk domain utama.
- Update `mainUrl` bila response redirect masih ke domain `rebahin*` yang valid.

- [ ] **Step 4: Jalankan test untuk memastikan lolos**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinFeedTest"`
Expected: PASS (4 tests passed).

---

### Task 4: Detail (`load`), Pengelompokan Episode, TMDb Opsional, & `loadLinks`

**Files:**
- Modify: `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXR.kt`
- Test: `RebahinXXiXR/src/test/kotlin/com/xr3ed/rebahinxxixr/RebahinPlaybackTest.kt`

**Interfaces:**
- Consumes: `RebahinXXiXR`, `JuicyCodesExtractor`, `AbyssExtractor`
- Produces: `load(url): LoadResponse?`, `loadLinks(data, isCasting, subtitleCallback, callback): Boolean`, `RebahinEpisodePayload` / helper parsing server & episode

- [ ] **Step 1: Tulis unit test yang gagal `RebahinPlaybackTest.kt`**

Uji memakai `HttpServer` lokal:
1. `load` halaman **Movie**: memparsing judul, sinopsis, genre, aktor, tahun, rating, trailer (`#iframe-trailer`), poster (`og:image` relatif dinormalkan ke `mainUrl`), tetap sukses saat `BuildConfig.XSTREAM_TMDB_API` kosong, dan menghasilkan `MovieLoadResponse` dengan `dataUrl` mengarah ke `/play`.
2. `load` halaman **Series** (`/series/...-season-4-.../` -> `/watch`): mengelompokkan tombol `#list-eps a.btn-eps` yang duplikat per server (`Ep 1` -> 2 server, `Ep 2` -> 2 server) menjadi 2 `Episode` terurut (`episode = 1`, `episode = 2`, `season = 4`), men-decode dan me-`.trim()` `data-iframe` Base64 (termasuk yang punya trailing whitespace) ke JSON list URL embed.
3. `loadLinks` dari `/play` film: membaca `#server-list .server[data-iframe]`, mendispatch ke `JuicyCodesExtractor` & `AbyssExtractor` (via `extractEmbedUrl` / `loadExtractor`), memancarkan link `.m3u8` dan `.mp4` (mengabaikan `#dlm` dan `#subl` kosong), dan mengembalikan `true`.
4. `loadLinks` dari JSON payload `Episode` series: memproses seluruh server URL pada payload dan mengembalikan `true`.
5. `load` pada konten NSFW/adult mengembalikan `null` dan `loadLinks` pada URL kosong/tanpa server mengembalikan `false`.

- [ ] **Step 2: Jalankan test untuk memastikan gagal**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinPlaybackTest"`
Expected: FAIL (`load` / `loadLinks` masih stub).

- [ ] **Step 3: Implementasi `load`, helper TMDb opsional (`BuildConfig.XSTREAM_TMDB_API`), parser episode `/watch`, dan `loadLinks` di `RebahinXXiXR.kt`**

- Deteksi tipe: `/series/` atau tombol `.mvi-cover[href*='/watch']` -> `TvSeries`/`AsianDrama`, selainnya `Movie`.
- Ekstrak `season` dari judul/URL series (`(?i)(?:season|s)\s*[-:.]?\s*(\d+)`), default `1`.
- Kelompokkan `.btn-eps` berdasarkan nomor episode (`(?i)(?:ep|eps|episode)\s*(\d+)`); gabungkan seluruh `data-iframe` Base64 yang sudah didekode & `.trim()`.
- Pada `loadLinks`, delegasikan ke `loadExtractor(embedUrl, "$mainUrl/", subtitleCallback, callback)`, plus fallback langsung ke `JuicyCodesExtractor().getUrl(...)` jika URL mengandung `/embed/` atau `/player/` dari host IP baru yang belum terdaftar, dan `AbyssExtractor().getUrl(...)` jika mengandung `abyss` / `hydrax`.
- Untuk TMDb opsional: hanya baca `BuildConfig.XSTREAM_TMDB_API.trim()`, jangan pernah hardcode key fallback.

- [ ] **Step 4: Jalankan test untuk memastikan lolos**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest --tests "com.xr3ed.rebahinxxixr.RebahinPlaybackTest"`
Expected: PASS (5 tests passed).

---

### Task 5: Build `.cs3`, Update `prebuilts/prebuilts.json`, & Verifikasi Penuh

**Files:**
- Create/Update: `prebuilts/RebahinXXiXR.cs3`
- Modify: `prebuilts/prebuilts.json`

**Interfaces:**
- Consumes: modul Gradle `:RebahinXXiXR`

- [ ] **Step 1: Jalankan seluruh unit test `RebahinXXiXR`**

Run: `.\gradlew :RebahinXXiXR:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL` dengan seluruh test di `RebahinXXiXRPluginTest`, `RebahinExtractorsTest`, `RebahinFeedTest`, `RebahinPlaybackTest` lolos.

- [ ] **Step 2: Build artifact rilis `.cs3`**

Run: `.\gradlew :RebahinXXiXR:make`
Expected: `BUILD SUCCESSFUL` dan `RebahinXXiXR/build/RebahinXXiXR.cs3` + `RebahinXXiXR/build/plugin-entry.json` terbentuk.

- [ ] **Step 3: Salin `.cs3` ke `prebuilts/RebahinXXiXR.cs3` dan perbarui `prebuilts/prebuilts.json`**

Salin `RebahinXXiXR/build/RebahinXXiXR.cs3` ke `prebuilts/RebahinXXiXR.cs3`, hitung `fileSize` dan `fileHash` (`sha256-...`) aktual, lalu tambahkan entri `RebahinXXiXR` ke `prebuilts/prebuilts.json` sesuai urutan alfabetis.

- [ ] **Step 4: Verifikasi JSON, hash/size `.cs3`, dan `git status`**

- Pastikan `prebuilts/prebuilts.json` valid JSON dan `fileSize` + `fileHash` cocok dengan `prebuilts/RebahinXXiXR.cs3`.
- Pastikan `git status --short` menunjukkan folder `RebahinXXiXR/` ter-ignore (tidak muncul sebagai untracked/tracked source).
