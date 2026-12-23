package com.xr3ed.liveevent.Settings

import android.annotation.SuppressLint
import android.content.res.Resources
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.*
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.lagradost.cloudstream3.CommonActivity.showToast
import com.lagradost.api.Log
import com.xr3ed.liveevent.LiveEventPlugin
import com.xr3ed.liveevent.LiveEventStorageManager
import com.xr3ed.liveevent.LiveEventUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LiveEventReorder(val plugin: LiveEventPlugin) : BottomSheetDialogFragment() {
    private val sm = LiveEventStorageManager
    private var extensions = emptyArray<LiveEventUtils.ExtensionInfo>()
    private val res: Resources? = plugin.resources
    private var selectedSection: LiveEventUtils.SectionInfo? = null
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
        return runCatching { findViewById<T>(id) }.getOrNull()
    }

    private fun View.makeTvCompatible() {
        LiveEventUtils.makeTvCompatible(this)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val root = getLayout("reorder", inflater, container)
            ?: return TextView(requireContext()).apply {
                text = "Gagal memuat tampilan pengurutan. Coba restart aplikasi."
                setPadding(48, 48, 48, 48)
            }

        val saveBtn = root.findView<TextView>("save")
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
                        showToast("Disimpan. Restart aplikasi untuk menerapkan.")
                        try {
                            dismissAllowingStateLoss()
                        } catch (e: Throwable) {
                            Log.e("LiveEvent", "Failed to dismiss reorder dialog: ${e.message}")
                        }
                    } else {
                        isSaving = false
                        saveBtn.isEnabled = true
                        showToast("Gagal menyimpan urutan")
                    }
                }
            }
        }

        val noSectionWarning = root.findView<TextView>("no_section_warning")
        val sectionsListView = root.findView<LinearLayout>("section_list")
        val appCtx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    sm.fetchExtensions(appCtx)
                } catch (e: Throwable) {
                    Log.e("LiveEvent", "Failed to fetch extensions for reorder: ${e.message}")
                    emptyArray()
                }
            }
            if (!isAdded || view == null) return@launch
            extensions = loaded
            extensionsLoaded = true
            saveBtn?.isEnabled = true
            if (sectionsListView != null) {
                updateSectionList(sectionsListView, inflater, container, noSectionWarning)
            }
        }

        return root
    }

    private fun updateSectionList(
        sectionsListView: LinearLayout,
        inflater: LayoutInflater,
        container: ViewGroup?,
        noSectionWarning: TextView? = null,
        currentSections: List<LiveEventUtils.SectionInfo>? = null
    ) {
        sectionsListView.removeAllViews()

        val displaySections = (currentSections ?: run {
            val freshSections = mutableListOf<LiveEventUtils.SectionInfo>()
            extensions.forEach { ext ->
                ext.sections?.filter { it.enabled }?.let { freshSections.addAll(it) }
            }
            freshSections
        }).sortedByDescending { it.priority }

        if (displaySections.isEmpty()) {
            noSectionWarning?.visibility = View.VISIBLE
            return
        }

        var counter = displaySections.size
        displaySections.forEach { section ->
            val sectionView = getLayout("list_section_reorder_item", inflater, container) ?: return@forEach
            val sectionName = sectionView.findView<TextView>("section_name") ?: return@forEach

            if (section.priority == 0) section.priority = counter
            sectionName.text = "${section.pluginName}: ${section.name}"

            val outlineDrawable = getDrawable("outline")
            sectionView.background = if (outlineDrawable != null) {
                LayerDrawable(
                    arrayOf(
                        ColorDrawable(if (section == selectedSection) 0x2200FF00 else Color.TRANSPARENT),
                        outlineDrawable
                    )
                )
            } else {
                ColorDrawable(if (section == selectedSection) 0x2200FF00 else Color.TRANSPARENT)
            }

            sectionView.setOnClickListener {
                when (selectedSection) {
                    null -> {
                        selectedSection = section
                        showToast("Terpilih! Ketuk posisi target.")
                        updateSectionList(
                            sectionsListView,
                            inflater,
                            container,
                            noSectionWarning,
                            displaySections
                        )
                    }
                    section -> {
                        selectedSection = null
                        updateSectionList(
                            sectionsListView,
                            inflater,
                            container,
                            noSectionWarning,
                            displaySections
                        )
                    }
                    else -> {
                        val selected = selectedSection!!
                        val sectionsMutable = displaySections.toMutableList()

                        val selectedIndex = sectionsMutable.indexOf(selected)
                        val targetIndex = sectionsMutable.indexOf(section)

                        if (selectedIndex != -1 && targetIndex != -1) {
                            sectionsMutable.removeAt(selectedIndex)
                            sectionsMutable.add(targetIndex, selected)

                            var p = sectionsMutable.size
                            sectionsMutable.forEach { s ->
                                s.priority = p--
                            }

                            selectedSection = null
                            updateSectionList(
                                sectionsListView,
                                inflater,
                                container,
                                noSectionWarning,
                                sectionsMutable
                            )
                        }
                    }
                }
            }

            val increaseBtn = sectionView.findView<ImageView>("increase")
            val decreaseBtn = sectionView.findView<ImageView>("decrease")
            if (increaseBtn != null) {
                getDrawable("triangle")?.let { increaseBtn.setImageDrawable(it) }
                increaseBtn.makeTvCompatible()
                increaseBtn.setOnClickListener {
                    val idx = displaySections.indexOf(section)
                    if (idx > 0) {
                        val newList = displaySections.toMutableList()
                        newList.removeAt(idx)
                        newList.add(idx - 1, section)
                        newList.forEachIndexed { index, sec -> sec.priority = newList.size - index }
                        updateSectionList(sectionsListView, inflater, container, noSectionWarning, newList)

                        sectionsListView.post {
                            for (i in 0 until sectionsListView.childCount) {
                                val child = sectionsListView.getChildAt(i)
                                val nameView = child.findView<TextView>("section_name")
                                if (nameView != null && nameView.text.contains(section.name, ignoreCase = true)) {
                                    child.findView<ImageView>("increase")?.requestFocus()
                                    break
                                }
                            }
                        }
                    } else {
                        showToast("Sudah di paling atas")
                    }
                }
            }
            if (decreaseBtn != null) {
                getDrawable("triangle")?.let { decreaseBtn.setImageDrawable(it) }
                decreaseBtn.rotation = 180f
                decreaseBtn.makeTvCompatible()
                decreaseBtn.setOnClickListener {
                    val idx = displaySections.indexOf(section)
                    if (idx < displaySections.lastIndex) {
                        val newList = displaySections.toMutableList()
                        newList.removeAt(idx)
                        newList.add(idx + 1, section)
                        newList.forEachIndexed { index, sec -> sec.priority = newList.size - index }
                        updateSectionList(sectionsListView, inflater, container, noSectionWarning, newList)

                        sectionsListView.post {
                            for (i in 0 until sectionsListView.childCount) {
                                val child = sectionsListView.getChildAt(i)
                                val nameView = child.findView<TextView>("section_name")
                                if (nameView != null && nameView.text.contains(section.name, ignoreCase = true)) {
                                    child.findView<ImageView>("decrease")?.requestFocus()
                                    break
                                }
                            }
                        }
                    } else {
                        showToast("Sudah di paling bawah")
                    }
                }
            }

            counter -= 1
            sectionsListView.addView(sectionView)
        }
    }

    override fun onDetach() {
        val act = activity ?: plugin.activity
        super.onDetach()
        plugin.showSettingsDeferred(act)
    }
}
