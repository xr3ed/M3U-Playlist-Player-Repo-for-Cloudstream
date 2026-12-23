package com.xr3ed.liveevent

import android.content.Context
import com.lagradost.api.Log
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.utils.DataStore.getKey
import com.lagradost.cloudstream3.utils.DataStore.getSharedPrefs
import com.lagradost.cloudstream3.utils.DataStore.setKey
import com.xr3ed.liveevent.LiveEventUtils.ExtensionInfo
import com.xr3ed.liveevent.LiveEventUtils.SectionInfo
import org.json.JSONArray
import org.json.JSONObject

object LiveEventStorageManager {
    // Kunci GENERAL (tidak mengandung kata 'list', 'home', atau 'layout')
    // agar 100% otomatis tersinkronisasi sebagai GENERAL (restoreGeneral: true) oleh Ultima phisher98
    const val KEY_SAVED_SECTIONS_DATA = "saved_sections_data"
    const val KEY_LIVE_EVENTS_CONFIG = "live_events_config"
    const val KEY_SAVED_SECTIONS_LIST = "saved_sections_list"
    const val KEY_FALLBACK_LIVE_SECTIONS = "live_sections_list"
    const val KEY_LEGACY_SECTIONS_LIST = "live_event_saved_sections_list"
    const val KEY_EXT_NAME_PREFIX = "live_event_prefix_tag"
    const val KEY_EXT_NAME_ON_HOME = "ext_name_on_home_live"
    const val KEY_LEGACY_EXT_NAME = "live_event_ext_name_on_home"
    const val KEY_LEGACY_EXTENSIONS = "LIVE_EVENT_EXTENSIONS_LIST"

    fun sectionFromJson(json: String): SectionInfo? {
        return try {
            val obj = JSONObject(json)
            SectionInfo(
                name = obj.optString("name", ""),
                url = obj.optString("url", ""),
                pluginName = obj.optString("pluginName", ""),
                enabled = obj.optBoolean("enabled", false),
                priority = obj.optInt("priority", 0)
            )
        } catch (e: Throwable) {
            Log.e("LiveEvent", "Failed to parse section JSON: ${e.message}")
            null
        }
    }

    fun extensionsToJson(value: Array<ExtensionInfo>): String {
        val arr = JSONArray()
        for (ext in value) {
            val extObj = JSONObject()
            extObj.put("name", ext.name ?: JSONObject.NULL)
            val secArr = JSONArray()
            ext.sections?.forEach { sec ->
                secArr.put(
                    JSONObject().apply {
                        put("name", sec.name)
                        put("url", sec.url)
                        put("pluginName", sec.pluginName)
                        put("enabled", sec.enabled)
                        put("priority", sec.priority)
                    }
                )
            }
            extObj.put("sections", if (ext.sections != null) secArr else JSONObject.NULL)
            arr.put(extObj)
        }
        return arr.toString()
    }

    fun extensionsFromJson(json: String): Array<ExtensionInfo> {
        val arr = JSONArray(json)
        val result = ArrayList<ExtensionInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val extObj = arr.optJSONObject(i) ?: continue
            val extName = if (extObj.isNull("name")) null else extObj.optString("name", "")
            val secArr = extObj.optJSONArray("sections")
            val sections = if (secArr != null) {
                val secList = ArrayList<SectionInfo>(secArr.length())
                for (j in 0 until secArr.length()) {
                    val secObj = secArr.optJSONObject(j) ?: continue
                    secList.add(
                        SectionInfo(
                            name = secObj.optString("name", ""),
                            url = secObj.optString("url", ""),
                            pluginName = secObj.optString("pluginName", extName ?: ""),
                            enabled = secObj.optBoolean("enabled", false),
                            priority = secObj.optInt("priority", 0)
                        )
                    )
                }
                secList.toTypedArray()
            } else {
                null
            }
            result.add(ExtensionInfo(name = extName, sections = sections))
        }
        return result.toTypedArray()
    }

    fun getExtNameOnHome(context: Context? = null): Boolean {
        val ctx = context ?: LiveEventPlugin.context ?: CloudStreamApp.context
        return ctx?.getKey<Boolean>(KEY_EXT_NAME_PREFIX)
            ?: ctx?.getKey<Boolean>(KEY_EXT_NAME_ON_HOME)
            ?: ctx?.getKey<Boolean>(KEY_LEGACY_EXT_NAME)
            ?: ctx?.getKey<Boolean>("LIVE_EVENT_EXT_NAME_ON_HOME")
            ?: true
    }

    fun setExtNameOnHome(context: Context?, value: Boolean) {
        val ctx = context ?: LiveEventPlugin.context ?: CloudStreamApp.context
        ctx?.setKey(KEY_EXT_NAME_PREFIX, value)
        ctx?.setKey(KEY_EXT_NAME_ON_HOME, value)
        ctx?.setKey(KEY_LEGACY_EXT_NAME, value)
    }

    /**
     * Membaca daftar section tersimpan sebagai String teks murni (identik dengan M3UPlaylistPlayer).
     * Format: pluginName||sectionName||sectionUrl||enabled||priority
     */
    fun getSavedSections(context: Context? = null): List<SectionInfo> {
        val ctx = context ?: LiveEventPlugin.context ?: CloudStreamApp.context ?: return emptyList()

        // 1. Baca dari format String generik (SyncCategory.SETTINGS / GENERAL di Ultima phisher98)
        val raw = ctx.getKey<String>(KEY_SAVED_SECTIONS_DATA)
            ?: ctx.getKey<String>(KEY_LIVE_EVENTS_CONFIG)
            ?: ctx.getKey<String>(KEY_SAVED_SECTIONS_LIST)
            ?: ctx.getKey<String>(KEY_FALLBACK_LIVE_SECTIONS)
            ?: ctx.getKey<String>(KEY_LEGACY_SECTIONS_LIST)

        if (!raw.isNullOrBlank()) {
            return raw.split("\n").mapNotNull { line ->
                if (line.isBlank()) return@mapNotNull null
                val parts = line.split("||")
                if (parts.size >= 4) {
                    val pluginName = parts[0].trim()
                    val sectionName = parts[1].trim()
                    val sectionUrl = parts[2].trim()
                    val enabled = parts[3].trim().toBoolean()
                    val priority = if (parts.size >= 5) parts[4].trim().toIntOrNull() ?: 0 else 0
                    SectionInfo(
                        name = sectionName,
                        url = sectionUrl,
                        pluginName = pluginName,
                        enabled = enabled,
                        priority = priority
                    )
                } else null
            }
        }

        // 2. Fallback baca dari legacy JSON format via org.json (hindari kotlin-reflect/StackOverflowError)
        try {
            val rawLegacy = ctx.getSharedPrefs().getString(KEY_LEGACY_EXTENSIONS, null)
            if (!rawLegacy.isNullOrBlank() && rawLegacy.trim().startsWith("[")) {
                val legacy = extensionsFromJson(rawLegacy)
                if (legacy.isNotEmpty()) {
                    val list = mutableListOf<SectionInfo>()
                    legacy.forEach { ext ->
                        ext.sections?.forEach { sec ->
                            list.add(sec)
                        }
                    }
                    return list
                }
            }
        } catch (_: Throwable) {}

        // 3. Fallback baca dari ULTIMA_EXTENSIONS_LIST via org.json jika data dipulihkan lewat Ultima Sync
        try {
            val rawUltima = ctx.getSharedPrefs().getString("ULTIMA_EXTENSIONS_LIST", null)
            if (!rawUltima.isNullOrBlank() && rawUltima.trim().startsWith("[")) {
                val ultimaExts = extensionsFromJson(rawUltima)
                val liveEntry = ultimaExts.find { it.name == "🔴 Live Event" || it.name == "Live Event" }
                if (liveEntry != null && !liveEntry.sections.isNullOrEmpty()) {
                    val list = mutableListOf<SectionInfo>()
                    liveEntry.sections?.forEach { sec ->
                        val parts = sec.url.split("||")
                        if (parts.size >= 3) {
                            list.add(
                                SectionInfo(
                                    name = parts[1].trim(),
                                    url = parts[2].trim(),
                                    pluginName = parts[0].trim(),
                                    enabled = sec.enabled,
                                    priority = sec.priority
                                )
                            )
                        } else {
                            list.add(sec)
                        }
                    }
                    if (list.isNotEmpty()) {
                        return list
                    }
                }
            }
        } catch (_: Throwable) {}

        return emptyList()
    }

    fun saveSections(context: Context?, sections: List<SectionInfo>): Boolean {
        val ctx = context ?: LiveEventPlugin.context ?: CloudStreamApp.context ?: return false
        return try {
            // Simpan sebagai plain text String persis seperti M3UPlaylistPlayer
            val raw = sections.joinToString("\n") {
                "${it.pluginName}||${it.name}||${it.url}||${it.enabled}||${it.priority}"
            }
            // Simpan ke kunci GENERAL (kategori GENERAL di Ultima phisher98)
            ctx.setKey(KEY_SAVED_SECTIONS_DATA, raw)
            ctx.setKey(KEY_LIVE_EVENTS_CONFIG, raw)
            ctx.setKey(KEY_SAVED_SECTIONS_LIST, raw)
            ctx.setKey(KEY_FALLBACK_LIVE_SECTIONS, raw)
            ctx.setKey(KEY_LEGACY_SECTIONS_LIST, raw)

            // Simpan format legacy sebagai raw JSON array tanpa Jackson/kotlin-reflect
            try {
                val grouped = sections.groupBy { it.pluginName }.map { (pName, sList) ->
                    ExtensionInfo(name = pName, sections = sList.toTypedArray())
                }.toTypedArray()
                ctx.getSharedPrefs().edit().putString(KEY_LEGACY_EXTENSIONS, extensionsToJson(grouped)).commit()
            } catch (e: Throwable) {
                Log.e("LiveEvent", "Failed to save legacy extensions JSON: ${e.message}")
            }
            true
        } catch (e: Throwable) {
            Log.e("LiveEvent", "Failed to save sections: ${e.stackTraceToString()}")
            false
        }
    }

    fun getCurrentExtensions(context: Context? = null): Array<ExtensionInfo> {
        val savedSections = getSavedSections(context)
        if (savedSections.isNotEmpty()) {
            return savedSections.groupBy { it.pluginName }.map { (pName, sList) ->
                ExtensionInfo(name = pName, sections = sList.toTypedArray())
            }.toTypedArray()
        }
        return emptyArray()
    }

    fun setCurrentExtensions(context: Context?, value: Array<ExtensionInfo>): Boolean {
        val allSections = value.flatMap { it.sections?.asList() ?: emptyList() }
        return saveSections(context, allSections)
    }

    fun deleteAllData(context: Context?) {
        val ctx = context ?: CloudStreamApp.context
        ctx?.setKey(KEY_SAVED_SECTIONS_LIST, null)
        ctx?.setKey(KEY_EXT_NAME_ON_HOME, null)
        ctx?.setKey(KEY_LEGACY_EXTENSIONS, null)
    }

    fun fetchExtensions(context: Context): Array<ExtensionInfo> {
        val providers = LiveEventUtils.getAllProviders()
        val cachedSections = getSavedSections(context)
        val filtered = providers.filter { provider ->
            !provider.javaClass.simpleName.contains("LiveEvent") && 
            !provider.javaClass.simpleName.contains("MyHomepage") && 
            !provider.name.contains("Live Event") &&
            provider.supportedTypes.contains(com.lagradost.cloudstream3.TvType.Live)
        }

        return filtered.map { provider ->
            val existingSections = cachedSections.filter { it.pluginName.equals(provider.name, ignoreCase = true) }
            val mainPages = try {
                provider.mainPage
            } catch (t: Throwable) {
                emptyList()
            }
            val sections = mainPages.map { section ->
                val existing = existingSections.find { it.name.equals(section.name, ignoreCase = true) }
                existing ?: SectionInfo(
                    name = section.name,
                    url = section.data,
                    pluginName = provider.name,
                    enabled = false,
                    priority = 0
                )
            }.toTypedArray()

            ExtensionInfo(
                name = provider.name,
                sections = sections
            )
        }.toTypedArray()
    }

    fun exportSettings(context: Context): String {
        val extNameOnHome = getExtNameOnHome(context)
        val sections = getSavedSections(context)
        val raw = sections.joinToString("\n") {
            "${it.pluginName}||${it.name}||${it.url}||${it.enabled}||${it.priority}"
        }

        val json = org.json.JSONObject().apply {
            put("extNameOnHome", extNameOnHome)
            put("sections", raw)
        }
        return android.util.Base64.encodeToString(
            json.toString().toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
        )
    }

    fun importSettings(context: Context, base64: String): Boolean {
        return try {
            val decodedBytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            val jsonStr = String(decodedBytes, Charsets.UTF_8)
            val json = org.json.JSONObject(jsonStr)

            val extNameOnHome = json.optBoolean("extNameOnHome", true)
            val raw = json.optString("sections", "")

            setExtNameOnHome(context, extNameOnHome)
            if (raw.isNotEmpty()) {
                val parsed = raw.split("\n").mapNotNull { line ->
                    if (line.isBlank()) return@mapNotNull null
                    val parts = line.split("||")
                    if (parts.size >= 4) {
                        SectionInfo(
                            name = parts[1].trim(),
                            url = parts[2].trim(),
                            pluginName = parts[0].trim(),
                            enabled = parts[3].trim().toBoolean(),
                            priority = if (parts.size >= 5) parts[4].trim().toIntOrNull() ?: 0 else 0
                        )
                    } else null
                }
                saveSections(context, parsed)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
