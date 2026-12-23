package com.xr3ed.liveevent.Settings

import android.annotation.SuppressLint
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.lagradost.api.Log
import com.lagradost.cloudstream3.CommonActivity.showToast
import com.xr3ed.liveevent.LiveEventPlugin
import com.xr3ed.liveevent.LiveEventStorageManager
import com.xr3ed.liveevent.LiveEventUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LiveEventConfigureExtensions(val plugin: LiveEventPlugin) : BottomSheetDialogFragment() {
    private val sm = LiveEventStorageManager
    private val res: Resources? = plugin.resources
    private var extensions = emptyArray<LiveEventUtils.ExtensionInfo>()
    private var extensionsLoaded = false
    private var isSaving = false

    private fun getResId(name: String, defType: String): Int {
        val r = res ?: return 0
        var id = r.getIdentifier(name, defType, "com.xr3ed")
        if (id == 0) id = r.getIdentifier(name, defType, "com.xr3ed.LiveEvent")
        if (id == 0) id = r.getIdentifier(name, defType, "com.xr3ed.liveevent")
        if (id == 0) id = r.getIdentifier(name, defType, null)
        return id
    }

    private fun getLayout(name: String, inflater: LayoutInflater, container: ViewGroup?): View? {
        val r = res ?: return null
        val id = getResId(name, "layout")
        if (id == 0) return null
        return runCatching { inflater.inflate(r.getLayout(id), container, false) }.getOrNull()
    }

    private fun getDrawable(name: String): Drawable? {
        val r = res ?: return null
        val id = getResId(name, "drawable")
        if (id == 0) return null
        return runCatching { r.getDrawable(id, null) }.getOrNull()
    }

    private fun <T : View> View.findView(name: String): T? {
        val id = getResId(name, "id")
        if (id == 0) return null
        return runCatching { this.findViewById<T>(id) }.getOrNull()
    }

    private fun View.makeTvCompatible() {
        LiveEventUtils.makeTvCompatible(this)
    }

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val settings = getLayout("configure_extensions", inflater, container)
            ?: return TextView(requireContext()).apply {
                text = "Gagal memuat tampilan pengaturan. Coba restart aplikasi."
                setPadding(48, 48, 48, 48)
            }

        // Save button
        val saveBtn = settings.findView<TextView>("save")
        if (saveBtn != null) {
            getDrawable("green_button")?.let { saveBtn.background = it }
            saveBtn.isEnabled = false
            saveBtn.setOnClickListener {
                if (!extensionsLoaded || isSaving) return@setOnClickListener
                val appCtx = context?.applicationContext ?: return@setOnClickListener
                isSaving = true
                saveBtn.isEnabled = false
                val snapshot = extensions
                viewLifecycleOwner.lifecycleScope.launch {
                    val savedOk = withContext(Dispatchers.IO) {
                        sm.setCurrentExtensions(appCtx, snapshot)
                    }
                    if (!isAdded) return@launch
                    if (savedOk) {
                        plugin.reload()
                        showToast("Disimpan")
                        try {
                            dismissAllowingStateLoss()
                        } catch (e: Throwable) {
                            Log.e("LiveEvent", "Failed to dismiss configure dialog: ${e.message}")
                        }
                    } else {
                        isSaving = false
                        saveBtn.isEnabled = true
                        showToast("Gagal menyimpan pengaturan")
                    }
                }
            }
        }

        // Extensions list
        val extensionsListLayout = settings.findView<LinearLayout>("extensions_list")
        val appCtx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    sm.fetchExtensions(appCtx)
                } catch (e: Throwable) {
                    Log.e("LiveEvent", "Failed to fetch extensions: ${e.message}")
                    emptyArray()
                }
            }
            if (!isAdded || view == null) return@launch
            extensions = loaded
            extensionsLoaded = true
            saveBtn?.isEnabled = true
            loaded.forEach { extension ->
                val extensionLayoutView = buildExtensionView(extension, inflater, container)
                if (extensionLayoutView != null) {
                    extensionsListLayout?.addView(extensionLayoutView)
                }
            }
        }

        return settings
    }

    private fun buildExtensionView(
        extension: LiveEventUtils.ExtensionInfo,
        inflater: LayoutInflater,
        container: ViewGroup?
    ): View? {
        fun buildSectionView(section: LiveEventUtils.SectionInfo): View? {
            val sectionView = getLayout("list_section_item", inflater, container) ?: return null
            val checkBox = sectionView.findView<CheckBox>("section_checkbox") ?: return null

            checkBox.text = section.name
            checkBox.makeTvCompatible()

            checkBox.isChecked = section.enabled
            checkBox.setOnCheckedChangeListener { _, isChecked ->
                section.enabled = isChecked
            }

            return sectionView
        }

        val extView = getLayout("list_extension_item", inflater, container) ?: return null
        val extensionDataBtn = extView.findView<LinearLayout>("extension_data") ?: return null
        val expandImage = extView.findView<ImageView>("expand_icon") ?: return null
        val extensionNameBtn = extensionDataBtn.findView<TextView>("extension_name") ?: return null
        val childList = extView.findView<LinearLayout>("sections_list") ?: return null

        getDrawable("triangle")?.let { expandImage.setImageDrawable(it) }
        expandImage.rotation = 90f

        var sectionsInflated = false
        extensionNameBtn.text = extension.name
        extensionDataBtn.makeTvCompatible()
        extensionDataBtn.setOnClickListener {
            val currentlyVisible = childList.isVisible
            if (!currentlyVisible && !sectionsInflated) {
                sectionsInflated = true
                extension.sections?.forEach { section ->
                    buildSectionView(section)?.let { childList.addView(it) }
                }
            }
            childList.visibility = if (currentlyVisible) View.GONE else View.VISIBLE
            expandImage.rotation = if (currentlyVisible) 90f else 180f
        }

        return extView
    }

    override fun onDetach() {
        val act = activity ?: plugin.activity
        super.onDetach()
        plugin.showSettingsDeferred(act)
    }
}
