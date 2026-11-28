package com.tttt.app.data.model

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException

/** Turns a downloaded archive into an installed model. */
class ModelInstaller(private val spec: ModelSpec, private val model: InstalledModel) {

    enum class Result { INSTALLED, CORRUPT }

    /**
     * Checks the archive's SHA-256 and extracts the model files from it. The archive is deleted
     * either way: after a success it isn't needed, after a failure it can't be trusted.
     */
    fun install(): Result {
        val archive = model.archiveFile
        try {
            if (!archive.exists() || !sha256Of(archive).equals(spec.sha256, ignoreCase = true)) {
                return Result.CORRUPT
            }
            extract(archive)
            model.directory.deleteRecursively()
            if (!model.extractionDirectory.renameTo(model.directory)) {
                throw IOException("Could not move the extracted model into place")
            }
            model.markInstalled()
            return Result.INSTALLED
        } catch (e: Exception) {
            // A damaged archive can make commons-compress throw more than IOException.
            model.directory.deleteRecursively()
            return Result.CORRUPT
        } finally {
            archive.delete()
            model.extractionDirectory.deleteRecursively()
        }
    }

    /** Extracts only the files named in the spec, by file name, ignoring the archive's folders. */
    private fun extract(archive: File) {
        val target = model.extractionDirectory
        target.deleteRecursively()
        if (!target.mkdirs()) throw IOException("Could not create $target")

        val extracted = mutableSetOf<String>()
        TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                val name = entry.name.substringAfterLast('/')
                if (entry.isFile && name in spec.files) {
                    File(target, name).outputStream().use { tar.copyTo(it) }
                    extracted += name
                }
            }
        }
        val missing = spec.files - extracted
        if (missing.isNotEmpty()) throw IOException("The archive has no $missing")
    }
}
