import com.android.build.gradle.BaseExtension
import com.android.tools.r8.CompilationMode
import com.android.tools.r8.OutputMode
import com.android.tools.r8.R8
import com.android.tools.r8.R8Command
import com.android.tools.r8.origin.Origin
import com.lagradost.cloudstream3.gradle.CloudstreamExtension
import com.lagradost.cloudstream3.gradle.tasks.CompileDexTask
import org.gradle.api.attributes.Attribute
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile
import java.util.Properties

buildscript {
    repositories {
        google()
        maven("https://maven.aliyun.com/repository/public")
        mavenCentral()
        maven("https://jitpack.io")
    }

    dependencies {
        classpath("com.android.tools.build:gradle:8.13.2")
        classpath("com.github.recloudstream.gradle:gradle:81b1d424d")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.0")
    }
}

allprojects {
    repositories {
        google()
        maven("https://maven.aliyun.com/repository/public")
        mavenCentral()
        maven("https://jitpack.io")
    }
}

// Load secrets from local.properties if available
val localProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use { load(it) }
    }
}

// Helper to read secret from local.properties or system environment or fallback
fun getSecret(key: String, fallback: String = ""): String {
    return localProperties.getProperty(key)
        ?: System.getenv(key)
        ?: fallback
}


fun Project.cloudstream(configuration: CloudstreamExtension.() -> Unit) = extensions.getByName<CloudstreamExtension>("cloudstream").configuration()

fun Project.android(configuration: BaseExtension.() -> Unit) = extensions.getByName<BaseExtension>("android").configuration()

subprojects {
    apply(plugin = "com.android.library")
    apply(plugin = "kotlin-android")
    apply(plugin = "com.lagradost.cloudstream3.gradle")

    cloudstream {
        setRepo("https://github.com/xr3ed/M3U-Playlist-Player-Repo-for-Cloudstream")
        authors = listOf("xr3ed")
    }

    android {
        namespace = "com.xr3ed"

        defaultConfig {
            minSdk = 21
            compileSdkVersion(35)
            targetSdk = 35

            // Inject secrets into BuildConfig
            buildConfigField("String", "CLONER_SIGNATURE", "\"${getSecret("CLONER_SIGNATURE", "dummy")}\"")
            buildConfigField("String", "BYPASS_PASSWORD", "\"\"")
            buildConfigField("String", "UPDATE_JSON_URL", "\"${getSecret("UPDATE_JSON_URL", "https://raw.githubusercontent.com/xr3ed/CloudStreamXR/main/update.json")}\"")
            buildConfigField("String", "FALLBACK_RELEASE_URL", "\"${getSecret("FALLBACK_RELEASE_URL", "https://github.com/xr3ed/CloudStreamXR")}\"")
            buildConfigField("String", "MOVIEBOX_SECRET_KEY_DEFAULT", "\"${getSecret("MOVIEBOX_SECRET_KEY_DEFAULT")}\"")
            buildConfigField("String", "MOVIEBOX_SECRET_KEY_ALT", "\"${getSecret("MOVIEBOX_SECRET_KEY_ALT")}\"")
            buildConfigField("String", "MOVIEBOX_TOKEN_B64", "\"${getSecret("MOVIEBOX_TOKEN_B64")}\"")
            buildConfigField("String", "CASTLE_SUFFIX", "\"${getSecret("CASTLE_SUFFIX")}\"")
            buildConfigField("String", "SIMKL_API", "\"${getSecret("SIMKL_API")}\"")
            buildConfigField("String", "MAL_API", "\"${getSecret("MAL_API")}\"")
            buildConfigField("String", "LAYARKACA_MAIN_URL", "\"${getSecret("LAYARKACA_MAIN_URL", "dummy")}\"")
            buildConfigField("String", "LAYARKACA_SERIES_URL", "\"${getSecret("LAYARKACA_SERIES_URL", "dummy")}\"")
            buildConfigField("String", "LAYARKACA_SEARCH_URL", "\"${getSecret("LAYARKACA_SEARCH_URL", "dummy")}\"")
            buildConfigField("String", "KLIKXXI_MAIN_URL", "\"${getSecret("KLIKXXI_MAIN_URL", "dummy")}\"")
            buildConfigField("String", "BYSE_POW_LR", "\"${getSecret("BYSE_POW_LR", "0")}\"")
            buildConfigField("String", "BYSE_POW_HR", "\"${getSecret("BYSE_POW_HR", "0")}\"")
            buildConfigField("String", "BYSE_API_CAPTCHA", "\"${getSecret("BYSE_API_CAPTCHA", "dummy")}\"")
            buildConfigField("String", "BYSE_API_VERIFY", "\"${getSecret("BYSE_API_VERIFY", "dummy")}\"")
            buildConfigField("String", "BYSE_API_SETTINGS", "\"${getSecret("BYSE_API_SETTINGS", "dummy")}\"")
            buildConfigField("String", "ABYSS_KEY_FORMAT", "\"${getSecret("ABYSS_KEY_FORMAT", "dummy")}\"")
            buildConfigField("String", "ABYSS_PATH_FORMAT", "\"${getSecret("ABYSS_PATH_FORMAT", "dummy")}\"")
            buildConfigField("String", "ABYSS_FINAL_FORMAT", "\"${getSecret("ABYSS_FINAL_FORMAT", "dummy")}\"")
            buildConfigField("String", "LIBRARY_PACKAGE_NAME", "\"com.xr3ed\"")
            val rawDracinUrl = getSecret("DRACINAIO_URL", "dummy")
            val base64DracinUrl = if (rawDracinUrl == "dummy") "dummy" else java.util.Base64.getEncoder().encodeToString(rawDracinUrl.toByteArray())
            buildConfigField("String", "DRACINAIO_URL", "\"$base64DracinUrl\"")
            buildConfigField("String", "CRICIFY_PROVIDER_SECRET1", "\"${getSecret("CRICIFY_PROVIDER_SECRET1")}\"")
            buildConfigField("String", "CRICIFY_PROVIDER_SECRET2", "\"${getSecret("CRICIFY_PROVIDER_SECRET2")}\"")
            buildConfigField("String", "PIKASHOW_API_KEY", "\"${getSecret("PIKASHOW_API_KEY")}\"")
            buildConfigField("String", "PIKASHOW_HMAC_SECRET", "\"${getSecret("PIKASHOW_HMAC_SECRET")}\"")
            buildConfigField("String", "CRICFY_FIREBASE_API_KEY", "\"${getSecret("CRICFY_FIREBASE_API_KEY")}\"")
            buildConfigField("String", "CRICFY_FIREBASE_APP_ID", "\"${getSecret("CRICFY_FIREBASE_APP_ID")}\"")
            buildConfigField("String", "CRICFY_FIREBASE_PROJECT_NUMBER", "\"${getSecret("CRICFY_FIREBASE_PROJECT_NUMBER")}\"")
            buildConfigField("String", "SKLIVE_KEY", "\"${getSecret("SKLIVE_KEY")}\"")
            buildConfigField("String", "SKLIVE_IV", "\"${getSecret("SKLIVE_IV")}\"")
            buildConfigField("String", "SKLIVE_V23_KEY", "\"${getSecret("SKLIVE_V23_KEY")}\"")
            buildConfigField("String", "SKLIVE_V23_IV", "\"${getSecret("SKLIVE_V23_IV")}\"")
            buildConfigField("String", "SKTECH_FIREBASE_API_KEY", "\"${getSecret("SKTECH_FIREBASE_API_KEY")}\"")
            buildConfigField("String", "SKTECH_FIREBASE_APP_ID", "\"${getSecret("SKTECH_FIREBASE_APP_ID")}\"")
            buildConfigField("String", "SKTECH_FIREBASE_PROJECT_NUMBER", "\"${getSecret("SKTECH_FIREBASE_PROJECT_NUMBER")}\"")
            buildConfigField("String", "XON_FIREBASE_API_KEY", "\"${getSecret("XON_FIREBASE_API_KEY")}\"")
            buildConfigField("String", "XON_FIREBASE_APP_ID", "\"${getSecret("XON_FIREBASE_APP_ID")}\"")
            buildConfigField("String", "XON_FIREBASE_PROJECT_NUMBER", "\"${getSecret("XON_FIREBASE_PROJECT_NUMBER")}\"")
            buildConfigField("String", "CINETV_SECRET_KEY_ENCRYPTED", "\"${getSecret("CINETV_SECRET_KEY_ENCRYPTED")}\"")
            buildConfigField("String", "CINETV_DES_KEY", "\"${getSecret("CINETV_DES_KEY")}\"")
            buildConfigField("String", "CINETV_DES_IV", "\"${getSecret("CINETV_DES_IV")}\"")
            buildConfigField("String", "CINETV_AES_KEY", "\"${getSecret("CINETV_AES_KEY")}\"")
            buildConfigField("String", "CINETV_AES_IV", "\"${getSecret("CINETV_AES_IV")}\"")
            buildConfigField("String", "CINETV_WS_SECRET", "\"${getSecret("CINETV_WS_SECRET")}\"")
            buildConfigField("String", "SMARTLINK_URL", "\"${getSecret("SMARTLINK_URL")}\"")
            buildConfigField("String", "SPEEDLINK_URL", "\"${getSecret("SPEEDLINK_URL")}\"")
            // RBTV+ secrets — disembunyikan agar tidak bisa dicari di GitHub
            buildConfigField("String", "RBTV_MAIN_URL", "\"${getSecret("RBTV_MAIN_URL")}\"")
            buildConfigField("String", "RBTV_API_HOST", "\"${getSecret("RBTV_API_HOST")}\"")
            buildConfigField("String", "RBTV_GIST_URL", "\"${getSecret("RBTV_GIST_URL")}\"")
            buildConfigField("String", "RBTV_PATH_BS", "\"${getSecret("RBTV_PATH_BS")}\"")
            buildConfigField("String", "RBTV_PATH_LIVE", "\"${getSecret("RBTV_PATH_LIVE")}\"")
            buildConfigField("String", "RBTV_PATH_DETAIL", "\"${getSecret("RBTV_PATH_DETAIL")}\"")
            buildConfigField("String", "RBTV_PATH_STREAM_DETAIL", "\"${getSecret("RBTV_PATH_STREAM_DETAIL")}\"")
            buildConfigField("String", "RBTV_USER_AGENT", "\"${getSecret("RBTV_USER_AGENT")}\"")
            buildConfigField("String", "RBTV_AES_KEY", "\"${getSecret("RBTV_AES_KEY")}\"")
            buildConfigField("String", "RBTV_AES_IV", "\"${getSecret("RBTV_AES_IV")}\"")
            // Xr3edEvent secrets — disembunyikan agar tidak bisa dicari di GitHub
            buildConfigField("String", "XR3EV_MAIN_URL", "\"${getSecret("XR3EV_MAIN_URL")}\"")
            buildConfigField("String", "XR3EV_API_URL", "\"${getSecret("XR3EV_API_URL")}\"")
            buildConfigField("String", "XR3EV_PLAYER_URL", "\"${getSecret("XR3EV_PLAYER_URL")}\"")
            buildConfigField("String", "XR3EV_STREAM_URL", "\"${getSecret("XR3EV_STREAM_URL")}\"")
            buildConfigField("String", "XR3EV_PASSWORD", "\"${getSecret("XR3EV_PASSWORD")}\"")
            buildConfigField("String", "XR3EV_SALT", "\"${getSecret("XR3EV_SALT")}\"")
            // xr3edXstream secrets — TMDB API key untuk akses listing film/TV
            buildConfigField("String", "XSTREAM_TMDB_API", "\"${getSecret("XSTREAM_TMDB_API")}\"")
            // FilmBoxOffice secrets — disembunyikan agar tidak bisa dicari di GitHub
            buildConfigField("String", "FBOX_OAUTH_CLIENT_ID", "\"${getSecret("FBOX_OAUTH_CLIENT_ID")}\"")
            buildConfigField("String", "FBOX_OAUTH_CLIENT_SECRET", "\"${getSecret("FBOX_OAUTH_CLIENT_SECRET")}\"")
        }

        testOptions {
            unitTests.isReturnDefaultValues = true
        }

        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_11
            targetCompatibility = JavaVersion.VERSION_11
        }


        tasks.withType<KotlinJvmCompile> {
            dependsOn("generateXrSecurityEnv")
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_11)
                freeCompilerArgs.addAll(
                    "-Xno-call-assertions",
                    "-Xno-param-assertions",
                    "-Xno-receiver-assertions",
                    "-Xannotation-default-target=param-property"
                )
            }
        }
    }

    val xrSecGenDir = project.layout.buildDirectory.dir("generated/xrsec/kotlin")
    tasks.register("generateXrSecurityEnv") {
        val outDir = xrSecGenDir.get().asFile
        outputs.dir(outDir)
        doLast {
            val maskBytes = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
            val enc = java.util.Base64.getEncoder()
            fun maskVal(raw: String): String {
                if (raw.isBlank()) return ""
                val b = raw.toByteArray(Charsets.UTF_8)
                val x = ByteArray(b.size) { i -> (b[i].toInt() xor maskBytes[i % maskBytes.size].toInt()).toByte() }
                return enc.encodeToString(x)
            }
            val pkgDir = File(outDir, "com/lagradost")
            pkgDir.mkdirs()
            val ktFile = File(pkgDir, "XrSecurityEnv.kt")
            val maskB64 = enc.encodeToString(maskBytes)
            val hubB64 = maskVal(getSecret("TELEMETRY_HUB_URL"))
            val tokB64 = maskVal(getSecret("TELEMETRY_INGEST_KEY"))
            val lpkB64 = maskVal(getSecret("HUB_LEASE_PUBLIC_KEY"))
            ktFile.writeText(
                """
                package com.lagradost

                internal object XrSecurityEnv {
                    private const val M = "$maskB64"
                    private const val H = "$hubB64"
                    private const val T = "$tokB64"
                    private const val P = "$lpkB64"

                    val hubUrl: String by lazy { dec(H) }
                    val ingestKey: String by lazy { dec(T) }
                    val leasePubKey: String by lazy { dec(P) }

                    private fun b64Decode(s: String): ByteArray {
                        try {
                            val res = android.util.Base64.decode(s, android.util.Base64.DEFAULT)
                            if (res != null && res.isNotEmpty()) return res
                        } catch (_: Throwable) {
                        }
                        return try {
                            val cls = Class.forName("java.util.Base64")
                            val decoder = cls.getMethod("getDecoder").invoke(null)
                            val decodeMethod = decoder.javaClass.getMethod("decode", String::class.java)
                            decodeMethod.invoke(decoder, s) as ByteArray
                        } catch (_: Throwable) {
                            ByteArray(0)
                        }
                    }

                    private fun dec(encoded: String): String {
                        if (encoded.isBlank() || M.isBlank()) return ""
                        return try {
                            val m = b64Decode(M)
                            val d = b64Decode(encoded)
                            if (m.isEmpty() || d.isEmpty()) return ""
                            val o = ByteArray(d.size)
                            for (i in d.indices) {
                                o[i] = (d[i].toInt() xor m[i % m.size].toInt()).toByte()
                            }
                            String(o, Charsets.UTF_8).trim()
                        } catch (_: Throwable) {
                            ""
                        }
                    }
                }
                """.trimIndent() + "\n"
            )
        }
    }

    afterEvaluate {
        extensions.findByType(BaseExtension::class.java)?.sourceSets?.getByName("main")?.java?.srcDir(xrSecGenDir)

        val enableR8 = !project.hasProperty("skipR8")
        val debugCompileJars = configurations.findByName("debugCompileClasspath")
            ?.incoming
            ?.artifactView {
                lenient(true)
                attributes.attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar")
            }
            ?.files

        tasks.withType(CompileDexTask::class.java).configureEach {
            inputs.property("xrR8Enabled", enableR8)
            inputs.property("xrR8RuleVersion", 3)
            if (debugCompileJars != null) {
                inputs.files(debugCompileJars)
            }
            doLast {
                if (!enableR8) return@doLast
                val dexOutFile = outputFile.get().asFile
                val pluginCls = pluginClassFile.get().asFile.takeIf { it.isFile }?.readText()?.trim().orEmpty()
                if (pluginCls.isBlank()) {
                    throw IllegalStateException("R8 requires non-empty pluginClassFile for ${project.name}")
                }

                val programFiles = linkedSetOf<java.nio.file.Path>()
                input.files.forEach { f ->
                    if (f.isDirectory) {
                        f.walkTopDown()
                            .filter { it.isFile && it.name.endsWith(".class", ignoreCase = true) }
                            .forEach { programFiles.add(it.toPath()) }
                    } else if (f.isFile && (f.name.endsWith(".jar", ignoreCase = true) || f.name.endsWith(".class", ignoreCase = true))) {
                        programFiles.add(f.toPath())
                    }
                }
                if (programFiles.isEmpty()) return@doLast

                val libFiles = linkedSetOf<java.nio.file.Path>()
                bootClasspath.files.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }.forEach {
                    libFiles.add(it.toPath())
                }
                debugCompileJars?.files?.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }?.forEach {
                    libFiles.add(it.toPath())
                }

                val rules = listOf(
                    "-dontwarn **",
                    "-ignorewarnings",
                    "-allowaccessmodification",
                    "-overloadaggressively",
                    "-repackageclasses 'o'",
                    "-renamesourcefileattribute SourceFile",
                    "-keepattributes *Annotation*,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod",
                    "-keep class kotlin.Metadata { *; }",
                    "-keep public class $pluginCls { public <init>(); public void load(...); }",
"-keep public class com.cloudstreamxr.CloudstreamXRPairing { public static java.lang.String requestPairingCodeJson(android.content.Context); }",
                    "-keep,allowshrinking class * extends com.lagradost.cloudstream3.MainAPI { public <init>(...); }",
                    "-keep,allowshrinking class * extends com.lagradost.cloudstream3.utils.ExtractorApi { public <init>(...); }",
                    "-keep class * extends com.fasterxml.jackson.core.type.TypeReference { *; }",
                    "-keep class * extends com.google.gson.reflect.TypeToken { *; }",
                    "-keep @com.fasterxml.jackson.annotation.JsonIgnoreProperties class ** { *; }",
                    "-keep @kotlinx.serialization.Serializable class ** { *; }",
                    "-keepclassmembers class * { @kotlinx.serialization.SerialName <fields>; @com.fasterxml.jackson.annotation.JsonProperty <fields>; @com.fasterxml.jackson.annotation.JsonProperty <methods>; @com.google.gson.annotations.SerializedName <fields>; }",
                    "-keepclasseswithmembers class * { public *** component1(); *; }",
                )

                val r8StageDir = dexOutFile.parentFile.resolve("r8-dex-stage")
                r8StageDir.deleteRecursively()
                r8StageDir.mkdirs()
                val mapFile = dexOutFile.parentFile.resolve("r8-mapping.txt")
                val seedsFile = dexOutFile.parentFile.resolve("r8-seeds.txt")

                val cmdBuilder = R8Command.builder()
                    .setMode(CompilationMode.RELEASE)
                    .setProguardCompatibility(false)
                    .setDisableTreeShaking(false)
                    .setDisableMinification(false)
                    .setMinApiLevel(minSdk.get())
                    .addProgramFiles(programFiles)
                    .addLibraryFiles(libFiles)
                    .addProguardConfiguration(rules, Origin.unknown())
                    .setOutput(r8StageDir.toPath(), OutputMode.DexIndexed)
                    .setProguardMapOutputPath(mapFile.toPath())
                    .setProguardSeedsConsumer(object : com.android.tools.r8.StringConsumer {
                        val sb = StringBuilder()
                        override fun accept(s: String, handler: com.android.tools.r8.DiagnosticsHandler) { sb.append(s) }
                        override fun finished(handler: com.android.tools.r8.DiagnosticsHandler) { seedsFile.writeText(sb.toString()) }
                    })

                R8.run(cmdBuilder.build())

                val r8Dex = r8StageDir.resolve("classes.dex")
                if (!r8Dex.isFile || r8Dex.length() == 0L) {
                    throw IllegalStateException("R8 did not produce classes.dex for ${project.name}")
                }
                dexOutFile.parentFile.listFiles()
                    ?.filter { it.isFile && it.name.startsWith("classes") && it.name.endsWith(".dex") }
                    ?.forEach { it.delete() }
                r8StageDir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".dex") }
                    ?.forEach { f -> f.copyTo(dexOutFile.parentFile.resolve(f.name), overwrite = true) }
                logger.lifecycle("R8 obfuscated ${project.name} -> ${dexOutFile.name} (${dexOutFile.length()} bytes)")
            }
        }
    }

    dependencies {
        val testImplementation by configurations
        testImplementation("junit:junit:4.13.2")
        testImplementation("org.robolectric:robolectric:4.11.1")
        testImplementation(files("${System.getProperty("user.home")}/.gradle/caches/cloudstream/cloudstream/cloudstream.jar"))
        val implementation by configurations
        val cloudstream by configurations
        cloudstream("com.lagradost:cloudstream3:pre-release")

        // Other dependencies
        implementation(kotlin("stdlib"))
        implementation("androidx.appcompat:appcompat:1.6.1")
        implementation("com.google.android.material:material:1.11.0")
        implementation("com.github.Blatzar:NiceHttp:0.4.16")
        implementation("org.jsoup:jsoup:1.22.1")
        implementation("androidx.annotation:annotation:1.9.1")
        implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.20.1")
        implementation("com.fasterxml.jackson.core:jackson-databind:2.20.1")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
        implementation("org.mozilla:rhino:1.9.0")
        implementation("me.xdrop:fuzzywuzzy:1.4.0")
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
        implementation("com.github.vidstige:jadb:v1.2.1")
        implementation("org.bouncycastle:bcpkix-jdk15on:1.70")
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}