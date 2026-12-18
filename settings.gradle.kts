rootProject.name = "xr3ed"

// This file sets what projects are included. All new projects should get automatically included unless specified in "disabled" variable.

val isCI = System.getenv("CI") == "true"
val targetTasks = gradle.startParameter.taskNames.joinToString(" ")
val alwaysExcluded = listOf("viuXR_direct_backup")
val disabled = if (isCI) {
    // Source code plugin private ada di .gitignore dan didistribusikan lewat prebuilts/.
    // Hanya exclude folder backup; modul open-source yang ter-track di Git otomatis di-build di CI.
    alwaysExcluded
} else {
    alwaysExcluded.filterNot {
        targetTasks.contains(it, ignoreCase = true)
    }
}

File(rootDir, ".").eachDir { dir ->
    if (!disabled.contains(dir.name) && File(dir, "build.gradle.kts").exists()) {
        include(dir.name)
    }
}

fun File.eachDir(block: (File) -> Unit) {
    listFiles()?.filter { it.isDirectory }?.forEach { block(it) }
}


// To only include a single project, comment out the previous lines (except the first one), and include your plugin like so:
// include("PluginName")
