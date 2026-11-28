package com.tttt.app.data.model

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress

class ModelDownloaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val content = ByteArray(200_000) { (it % 251).toByte() }
    private val requestedRanges = mutableListOf<String?>()
    private lateinit var server: HttpServer

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/model.tar.bz2") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range")
            requestedRanges += range
            val start = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            exchange.sendResponseHeaders(if (start > 0) 206 else 200, (content.size - start).toLong())
            exchange.responseBody.use { it.write(content, start, content.size - start) }
        }
        server.createContext("/missing") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        server.start()
    }

    @After
    fun stopServer() = server.stop(0)

    private fun spec(path: String = "/model.tar.bz2") = ModelSpec(
        url = "http://127.0.0.1:${server.address.port}$path",
        sha256 = "",
        archiveBytes = content.size.toLong(),
        requiredFreeBytes = 1_000_000,
        files = emptyList(),
    )

    private val model by lazy { InstalledModel(temporaryFolder.newFolder("model-root")) }

    @Test
    fun downloadsTheWholeFile() = runTest {
        val progress = mutableListOf<Long>()

        ModelDownloader(spec(), model).download { progress += it }

        assertArrayEquals(content, model.archiveFile.readBytes())
        assertEquals(listOf<String?>(null), requestedRanges)
        assertEquals(content.size.toLong(), progress.last())
    }

    @Test
    fun continuesAnInterruptedDownload() = runTest {
        model.archiveFile.parentFile!!.mkdirs()
        model.archiveFile.writeBytes(content.copyOf(50_000))

        ModelDownloader(spec(), model).download {}

        assertArrayEquals(content, model.archiveFile.readBytes())
        assertEquals(listOf<String?>("bytes=50000-"), requestedRanges)
    }

    @Test(expected = DownloadRejectedException::class)
    fun notFoundIsNotRetried() = runTest {
        ModelDownloader(spec("/missing"), model).download {}
    }

    @Test
    fun spaceCheckCountsWhatIsAlreadyDownloaded() {
        val downloader = ModelDownloader(spec(), model)
        assertFalse(downloader.hasEnoughSpace(usableBytes = 900_000))

        model.archiveFile.parentFile!!.mkdirs()
        model.archiveFile.writeBytes(ByteArray(100_000))
        assertTrue(downloader.hasEnoughSpace(usableBytes = 900_000))
    }
}
