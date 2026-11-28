package com.tttt.app.data.model

import java.io.File

/**
 * Where the model lives in the app's storage.
 *
 * @param rootDirectory a folder of its own, outside backups (e.g. under `noBackupFilesDir`).
 */
class InstalledModel(val rootDirectory: File) {
    /** The archive while it downloads; deleted after installing. */
    val archiveFile = File(rootDirectory, "model.tar.bz2")

    /** The extracted model files. */
    val directory = File(rootDirectory, "model")

    /** Written last, so a half-extracted model never counts as installed. */
    private val completeMarker = File(directory, ".complete")

    /** Extraction happens here first, then the folder is renamed to [directory]. */
    internal val extractionDirectory = File(rootDirectory, "model.extracting")

    fun isInstalled(): Boolean = completeMarker.exists()

    fun file(name: String): File = File(directory, name)

    internal fun markInstalled() {
        completeMarker.createNewFile()
    }
}
