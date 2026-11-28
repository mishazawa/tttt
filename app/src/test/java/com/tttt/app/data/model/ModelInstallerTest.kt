package com.tttt.app.data.model

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelInstallerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val model by lazy { InstalledModel(temporaryFolder.newFolder("model-root")) }

    private fun specFor(archive: File, files: List<String> = listOf("model.onnx", "tokens.txt")) = ModelSpec(
        url = "https://example.com/model.tar.bz2",
        sha256 = sha256Of(archive),
        archiveBytes = archive.length(),
        requiredFreeBytes = 0,
        files = files,
    )

    /** Writes a `.tar.bz2` laid out like the sherpa-onnx model archives. */
    private fun writeArchive(entries: Map<String, String>) {
        TarArchiveOutputStream(BZip2CompressorOutputStream(model.archiveFile.outputStream())).use { tar ->
            for ((name, content) in entries) {
                val bytes = content.toByteArray()
                tar.putArchiveEntry(TarArchiveEntry(name).apply { size = bytes.size.toLong() })
                tar.write(bytes)
                tar.closeArchiveEntry()
            }
        }
    }

    private val modelArchive = mapOf(
        "./sherpa-onnx-model/model.onnx" to "weights",
        "./sherpa-onnx-model/tokens.txt" to "tokens",
        "./sherpa-onnx-model/test_wavs/en.wav" to "wav",
    )

    @Test
    fun installsOnlyTheNeededFiles() {
        writeArchive(modelArchive)
        val installer = ModelInstaller(specFor(model.archiveFile), model)

        assertEquals(ModelInstaller.Result.INSTALLED, installer.install())

        assertTrue(model.isInstalled())
        assertEquals("weights", model.file("model.onnx").readText())
        assertEquals("tokens", model.file("tokens.txt").readText())
        assertFalse(model.file("en.wav").exists())
        assertFalse(model.archiveFile.exists())
    }

    @Test
    fun wrongChecksumDeletesArchive() {
        writeArchive(modelArchive)
        val spec = specFor(model.archiveFile).copy(sha256 = "0".repeat(64))

        assertEquals(ModelInstaller.Result.CORRUPT, ModelInstaller(spec, model).install())

        assertFalse(model.isInstalled())
        assertFalse(model.archiveFile.exists())
    }

    @Test
    fun archiveWithoutAModelFileIsCorrupt() {
        writeArchive(mapOf("./sherpa-onnx-model/tokens.txt" to "tokens"))

        assertEquals(ModelInstaller.Result.CORRUPT, ModelInstaller(specFor(model.archiveFile), model).install())

        assertFalse(model.isInstalled())
        assertFalse(model.directory.exists())
    }

    @Test
    fun brokenArchiveWithMatchingChecksumIsCorrupt() {
        model.archiveFile.parentFile!!.mkdirs()
        model.archiveFile.writeText("not a bzip2 file")

        assertEquals(ModelInstaller.Result.CORRUPT, ModelInstaller(specFor(model.archiveFile), model).install())

        assertFalse(model.isInstalled())
    }
}
