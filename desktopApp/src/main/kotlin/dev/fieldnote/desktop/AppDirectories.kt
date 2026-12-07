package dev.fieldnote.desktop

import java.io.File

/** Where Fieldnote keeps its files on each desktop OS. */
internal object AppDirectories {
    private val home = File(System.getProperty("user.home"))
    private val os = System.getProperty("os.name").lowercase()

    /** The private data folder: database and settings. */
    val data: File = when {
        "mac" in os -> File(home, "Library/Application Support/Fieldnote")
        "win" in os -> File(System.getenv("APPDATA") ?: home.path, "Fieldnote")
        else -> File(System.getenv("XDG_DATA_HOME") ?: File(home, ".local/share").path, "fieldnote")
    }.apply { mkdirs() }

    /** Where CSV exports are written, easy to find for the researcher. */
    val exports: File = File(File(home, "Documents").takeIf { it.isDirectory } ?: home, "Fieldnote exports")

    /** True on macOS. */
    val isMac: Boolean = "mac" in os

    /** True on Linux. */
    val isLinux: Boolean = "linux" in os
}
