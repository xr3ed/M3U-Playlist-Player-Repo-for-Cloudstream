package com.xr3ed.liveevent

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentActivity
import com.lagradost.api.Log
import com.lagradost.cloudstream3.MainActivity
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.utils.DataStore.getKey
import com.lagradost.cloudstream3.utils.DataStore.setKey
import com.xr3ed.liveevent.Settings.LiveEventSettings

@CloudstreamPlugin
class LiveEventPlugin : Plugin() {
    var activity: AppCompatActivity? = null
    var pluginContext: Context? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        var context: Context? = null
        const val SETTINGS_DIALOG_TAG = "LiveEventSettingsDialog"
        const val CONFIGURE_DIALOG_TAG = "LiveEventConfigureDialog"
        const val REORDER_DIALOG_TAG = "LiveEventReorderDialog"
    }

    override fun load(context: Context) {
        LiveEventPlugin.context = context
        this.pluginContext = context
        activity = context as? AppCompatActivity

        migrateIfNeeded(context)

        registerMainAPI(LiveEvent(this))

        openSettings = { ctx ->
            val act = ctx as? FragmentActivity ?: activity
            showSettingsNow(act)
        }
    }

    fun showSettingsNow(targetActivity: FragmentActivity?) {
        val act = targetActivity ?: activity
        if (act == null || act.isFinishing || act.isDestroyed) {
            Log.e("LiveEvent", "Activity is not valid, cannot show settings dialog")
            return
        }
        val fm = act.supportFragmentManager
        if (fm.isStateSaved || fm.isDestroyed) {
            Log.e("LiveEvent", "FragmentManager state saved/destroyed, skip showing settings dialog")
            return
        }
        try {
            if (fm.findFragmentByTag(SETTINGS_DIALOG_TAG) == null) {
                LiveEventSettings(this).show(fm, SETTINGS_DIALOG_TAG)
            }
        } catch (e: Throwable) {
            Log.e("LiveEvent", "Failed to show settings dialog: ${e.message}")
        }
    }

    fun showSettingsDeferred(targetActivity: FragmentActivity?) {
        val act = targetActivity ?: activity ?: return
        mainHandler.post {
            if (!act.isFinishing && !act.isDestroyed && !act.isChangingConfigurations) {
                showSettingsNow(act)
            }
        }
    }

    private fun migrateIfNeeded(context: Context) {
        val primaryData = context.getKey<String>(LiveEventStorageManager.KEY_SAVED_SECTIONS_DATA)
        if (!primaryData.isNullOrBlank()) {
            return // Migration already completed, avoid redundant disk writes on boot
        }

        val currentData = context.getKey<String>(LiveEventStorageManager.KEY_LIVE_EVENTS_CONFIG)
            ?: context.getKey<String>(LiveEventStorageManager.KEY_SAVED_SECTIONS_LIST)
            ?: context.getKey<String>(LiveEventStorageManager.KEY_FALLBACK_LIVE_SECTIONS)
            ?: context.getKey<String>(LiveEventStorageManager.KEY_LEGACY_SECTIONS_LIST)

        if (!currentData.isNullOrBlank()) {
            context.setKey(LiveEventStorageManager.KEY_SAVED_SECTIONS_DATA, currentData)
            context.setKey(LiveEventStorageManager.KEY_LIVE_EVENTS_CONFIG, currentData)
            context.setKey(LiveEventStorageManager.KEY_SAVED_SECTIONS_LIST, currentData)
        }
    }

    fun reload() {
        val act = activity ?: return
        if (act.isFinishing || act.isDestroyed) return
        mainHandler.post {
            try {
                MainActivity.bookmarksUpdatedEvent.invoke(true)
                MainActivity.reloadLibraryEvent.invoke(true)
            } catch (e: Throwable) {
                Log.e("LiveEvent", "Reload event failed: ${e.message}")
            }
        }
    }
}
