# Desain Plugin Cloudstream `RebahinXXiXR`

## Tujuan & Latar Belakang
Membuat modul plugin Cloudstream baru bernama `RebahinXXiXR` untuk sumber situs `https://rebahinxxi3.mom/` di repo `M3U-Playlist-Player-Repo-for-Cloudstream`. Situs memakai tema WordPress `indoxxi` (PsyPlay) dengan halaman daftar `.ml-item`, pemutar berbasis halaman `/play` (film) dan `/watch` (series), serta host embed JuicyCodes (`178.211.139.171`, `199.87.210.226`) dan Abyss (`player.abyssplayer.com`).

## Ruang Lingkup
- **Goals:**
  - Modul standalone `RebahinXXiXR` mengikuti arsitektur repo (`SecurityHelper` `verifyApp` + `registerBlockedProvider`, `BuildConfig`, dan rilis prebuilt `.cs3`).
  - Penanganan Cloudflare Managed Challenge pada domain utama `rebahinxxi3.mom` menggunakan `com.lagradost.cloudstream3.network.CloudflareKiller`.
  - Halaman utama (`getMainPage`) dengan kategori film, series, negara, dan genre nyata dari situs beserta pagination.
  - Pencarian (`search` & `quickSearch`) memakai `/?s=<query>` dan `/page/<n>/?s=<query>`.
  - Parsing detail (`load`) untuk `Movie` dan `TvSeries`/`AsianDrama`, mengelompokkan tombol episode `.btn-eps` yang duplikat per server menjadi satu `Episode` dengan daftar server embed lengkap.
  - Ekstraksi video (`loadLinks` + custom `ExtractorApi`):
    - Decoder native Kotlin untuk `_juicycodes(...)` (`178.211.139.171`, `199.87.210.226`) dengan pengiriman header konsisten (`User-Agent`, `Accept-Language`, `Referer`) hingga level `.m3u8` / `.ts` agar tidak ditolak `403 Invalid signature.`.
    - `AbyssExtractor` (`player.abyssplayer.com`, `abyss.to`, `abysscdn.com`, `hydrax.net`, `hydrax.top`) memakai dekripsi AES-CTR yang sudah terbukti di `GudangFilmXR`.
    - Fallback `loadExtractor` untuk link pihak ketiga lain jika muncul.
  - Integrasi TMDb opsional membaca `BuildConfig.XSTREAM_TMDB_API` (tanpa hardcoded fallback key); bila kosong, otomatis pakai metadata HTML situs.
- **Non-Goals:**
  - Tidak mendukung konten dewasa (`/genre/adult/` atau konten NSFW difilter).
  - Tidak menambah UI pengaturan/login khusus di `openSettings` (kecuali dialog blokir bawaan `registerBlockedProvider` bila APK tidak sah).
- **Anti-Goals:**
  - Tidak men-commit source folder `RebahinXXiXR/` atau secret `local.properties` ke Git (mengikuti pola prebuilt-only repo).
  - Tidak menuliskan nilai secret/API key secara hardcoded sebagai fallback di source Kotlin maupun `build.gradle.kts`.
  - Tidak memanggil WebView atau Rhino untuk `_juicycodes` saat dekode string native lebih cepat dan bebas jebakan `freeze_devtools`.

## Batasan & Ketentuan Teknis
1. **Proteksi Aplikasi:** `RebahinXXiXRPlugin` wajib memanggil `verifyApp(context, BuildConfig.CLONER_SIGNATURE, BuildConfig.BYPASS_PASSWORD)`; jika gagal, panggil `registerBlockedProvider(this, "RebahinXXiXR")` dan `return`.
2. **Signature Stream JuicyCodes (`*.groovy.monster`):** Server CDN memvalidasi `token` terhadap IP, `User-Agent`, dan `Accept-Language` yang dipakai saat memuat halaman embed. Nilai `User-Agent` dan `Accept-Language` pada request halaman embed dan pada `ExtractorLink.headers` (`Referer` origin embed) harus identik.
3. **Cloudflare:** Endpoint `rebahinxxi3.mom` mengembalikan `403 Cf-Mitigated: challenge` pada HTTP client biasa; seluruh request ke domain utama wajib memakai instance `CloudflareKiller` yang sama agar cookie `cf_clearance` tersimpan antar-request.

## Pendekatan yang Dipertimbangkan
1. **Pendekatan A — Modul Standalone `RebahinXXiXR` + Native JuicyCodes & Abyss Extractors (Dipilih):**
   - Kode terisolasi, ringan, langsung mendekode `_juicycodes` di Kotlin tanpa WebView/Rhino, dan tidak mengganggu `GudangFilmXR` yang memakai CMS GMR berbeda.
2. **Pendekatan B — Modul Standalone + `WebViewResolver` / Rhino JS (Ditolak):**
   - Lebih lambat dan rawan terblokir mekanisme anti-devtools (`freeze_devtools`) pada `player.js`.
3. **Pendekatan C — Gabung ke `GudangFilmXR` (Ditolak):**
   - Struktur DOM (`.ml-item` vs `.gmr-item`) dan sistem player (`data-iframe` Base64 + JuicyCodes vs Playsobat) berbeda total.

## Rincian Desain Modul

### 1. Struktur File
- `RebahinXXiXR/build.gradle.kts`
  - `version = 1`, `namespace = "com.xr3ed.rebahinxxixr"`, `buildFeatures { buildConfig = true }`.
  - `sourceSets` menyertakan `${project.rootDir}/shared/src/main/kotlin`.
  - `cloudstream`: `language = "id"`, `authors = listOf("xr3ed")`, `status = 1`, `tvTypes = listOf("Movie", "TvSeries", "AsianDrama")`, `iconUrl` favicon resmi.
- `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXRPlugin.kt`
  - `@CloudstreamPlugin`, verifikasi `verifyApp`, lalu `registerMainAPI(RebahinXXiXR())` dan `registerExtractorAPI(...)` untuk `JuicyCodesExtractor` (`178.211.139.171`, `199.87.210.226`) serta `AbyssExtractor` (`player.abyssplayer.com`, `abyss.to`, `abysscdn.com`, `hydrax.net`, `hydrax.top`).
- `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinXXiXR.kt`
  - Implementasi `MainAPI` (`mainUrl = "https://rebahinxxi3.mom"`, `name = "RebahinXXiXR"`, `lang = "id"`, `hasMainPage = true`, `hasQuickSearch = true`, `hasDownloadSupport = true`).
  - Auto-update `mainUrl` jika terjadi redirect domain yang masih valid.
  - `CloudflareKiller()` shared instance untuk request `app.get` ke situs utama.
- `RebahinXXiXR/src/main/kotlin/com/xr3ed/rebahinxxixr/RebahinExtractors.kt`
  - `JuicyCodesExtractor` (open class dengan subkelas host IP embed, plus helper fungsi dekode `_juicycodes` yang bisa diuji unit test).
  - `AbyssExtractor` dan varian domainnya (mengikuti logika AES-CTR `const datas` yang terverifikasi pada `player.abyssplayer.com`).
- `RebahinXXiXR/src/test/kotlin/com/xr3ed/rebahinxxixr/RebahinParserTest.kt`
  - Unit test lokal untuk dekoder `_juicycodes`, ekstraksi `data-iframe` Base64, pengelompokan episode series, dan parsing kartu `.ml-item`.

### 2. Spesifikasi Teknis Extractor & Parsing
- **Algoritma Dekoder `_juicycodes(...)` (`JuicyCodesExtractor`):**
  1. Ekstrak seluruh string literal di dalam panggilan `_juicycodes(...)` pada HTML embed (digabung bila dipisah operator `+`, misal `"..."+"..."`).
  2. Hitung `salt` dari 3 karakter terakhir (`raw.takeLast(3)`): tiap karakter dikonversi ke digit `(ch.code - 100)`, lalu digabung menjadi integer `salt`.
  3. Ambil payload `raw.dropLast(3)`, ubah `_` -> `+` dan `-` -> `/`, tambahkan padding `=` agar panjang kelipatan 4, lalu decode Base64 menjadi string simbol (di `player.js`, `str_decode`/ROT13 dipanggil 2x sehingga saling meniadakan).
  4. Petakan tiap simbol terhadap tabel statis `['`', '%', '-', '+', '*', '$', '!', '_', '^', '=']` ke indeks digit `0..9`.
  5. Pecah deretan digit per 4 karakter (`chunked(4)`): tiap 4 digit diubah ke `Int`, dihitung `((chunk % 1000) - salt).toChar()`, menghasilkan skrip JS `var config = {...}; ...`.
  6. Parse JSON `var config = {...};` dan ambil `sources.file` sebagai URL HLS `.m3u8` (`*.groovy.monster`). Tidak perlu request `/ping`; cukup kirim `User-Agent` dan `Accept-Language` yang identik dengan request halaman embed serta `Referer: <origin-embed>/` di `ExtractorLink.headers` (terbukti mengembalikan `200 OK` `application/vnd.apple.mpegurl`).
  7. Field `tracks` di `config` hanya berisi thumbnail (`kind: "thumbnails"` / `sprite.vtt`), bukan subtitle dialog.
- **Listing (`getMainPage` & `search`):**
  - `mainPageOf`: `/movies/` (Film Terbaru), `/series/` (Series Terbaru), `/genre/drama-korea/`, `/genre/drama-china/`, `/genre/drama-jepang/`, `/genre/westseries/`, `/genre/thailand-series/`, `/genre/series-indonesia/`, `/genre/animation/`, `/genre/action/`, `/genre/horror/`, `/genre/romance/`, `/genre/comedy/`, `/genre/thriller/`, `/genre/crime/`.
  - Pagination halaman `page > 1`: sisipkan `/page/$page/` sebelum query string (contoh `/movies/page/2/` atau `/page/2/?s=query`).
  - Tiap `.ml-item` membaca `a.ml-mask[href]`, `title` atau `.mli-info h2`, poster dari `img.mli-thumb` (`attr("data-original").ifBlank { attr("src") }`), `span.mli-quality`, `span.mli-rating`, dan `.mli-eps` (penanda series). Filter item adult/NSFW.
- **Detail (`load`) & Multi-Season:**
  - Setiap season pada `rebahinxxi3.mom` dipisah menjadi post URL tersendiri (misal `.../series/nonton-stranger-things-season-1-sub-indo/`), dan `/watch` hanya berisi satu daftar datar `#list-eps a.btn-eps`. Ekstrak nomor `season` dari judul/URL series (pola `Season \d+` / `S\d+`, fallback `1`).
  - Ambil metadata HTML: judul, poster (`og:image` / `.mvic-thumb`), sinopsis (`.desc`), genre (`.mvic-info a[href*='/genre/']`), aktor/sutradara, tahun rilis, durasi, rating, dan trailer YouTube (`#iframe-trailer`). Opsional perkaya dengan TMDb bila `BuildConfig.XSTREAM_TMDB_API` tidak kosong.
  - Untuk **Movie**: data episode/play adalah `<detailUrl>/play` (dari `.mvi-cover` atau fallback `url.trimEnd('/') + "/play"`).
  - Untuk **Series**: fetch `<detailUrl>/watch`, parse seluruh `#list-eps a.btn-eps`, kelompokkan berdasarkan nomor episode (`Ep \d+`), decode dan `.trim()` nilai `data-iframe` Base64 menjadi JSON array URL embed untuk field `Episode.data`.
- **Pemutaran (`loadLinks`) & Modal `#dlm`/`#subl`:**
  - Modal `#dlm` dan `#subl` pada situs saat ini kosong / placeholder (`href=""`), sehingga diabaikan (keputusan desain: fokus penuh pada daftar server `data-iframe` di `#server-list .server` untuk film dan payload JSON dari `.btn-eps` untuk series).
  - Iterasi setiap URL embed yang sudah di-trim; jalankan ekstraksi (via `loadExtractor` atau pemanggilan langsung `JuicyCodesExtractor` / `AbyssExtractor` bila host IP baru belum terdaftar eksplisit).

### 3. Integrasi Repo
- Tambah `/RebahinXXiXR/` di `.gitignore`.
- Tambah `"RebahinXXiXR"` ke daftar `disabled` (`isCI` dan `else`) di `settings.gradle.kts`.
- Build dengan `.\gradlew :RebahinXXiXR:make`, salin `RebahinXXiXR\build\RebahinXXiXR.cs3` ke `prebuilts\RebahinXXiXR.cs3`, dan daftarkan entrinya di `prebuilts\prebuilts.json`.

## Yang Diserahkan ke Implementer
- Urutan/pilihan lengkap daftar kategori `mainPageOf` sesuai menu yang ada di situs.
- Detail nama tampilan server (misalnya `"Rebahin HLS"` / `"Abyss"` + label kualitas `1080p`/`720p`) dan penanganan fallback bila di kemudian hari muncul host JuicyCodes dengan IP baru (misalnya deteksi pola path `/embed/` atau `/player/` + `_juicycodes(`).
- Implementasi helper unit test untuk memverifikasi dekoder `_juicycodes` dan parser HTML tanpa menyentuh network live.
