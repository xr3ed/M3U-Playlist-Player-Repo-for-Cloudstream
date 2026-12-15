rootProject.name = "xr3ed"

// This file sets what projects are included. All new projects should get automatically included unless specified in "disabled" variable.

val isCI = System.getenv("CI") == "true"
val targetTasks = gradle.startParameter.taskNames.joinToString(" ")
val disabled = if (isCI) {
    listOf<String>("CloudstreamXR", "idliXR", "AnichinXR", "KepalaBergetarXR", "LayarKacaXR", "KlikXXiXR", "GudangFilmXR", "OtakudesuXR", "SportsurgeXR", "RBTVPlus", "HaruFilmXR", "DracinAIO", "SamehadakuXR", "NontonAnimeIDXR", "KuronimeXR", "xr3edFlix", "vidioXR", "wetvXR", "primeXR", "visionXR", "MyHomepage", "DopamineTV", "ViuXR", "viuXR_direct_backup", "BoneTV", "AnimeSailXR", "BiliTVXR", "BstationXR", "RebahinXR", "TokusatsuIndoXR", "M3UPlaylistPlayer")
} else {
    listOf<String>("AnichinXR", "KepalaBergetarXR", "LayarKacaXR", "KlikXXiXR", "OtakudesuXR", "SamehadakuXR", "NontonAnimeIDXR", "KuronimeXR", "xr3edFlix", "vidioXR", "wetvXR", "primeXR", "visionXR", "MyHomepage", "BiliTVXR", "BstationXR", "RebahinXR", "TokusatsuIndoXR", "viuXR_direct_backup").filterNot {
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
