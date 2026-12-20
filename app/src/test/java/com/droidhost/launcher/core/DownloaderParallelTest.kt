package com.droidhost.launcher.core

import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DownloaderParallelTest {
    private val data = ByteArray(9_000_000) { (it * 7 % 251).toByte() }
    private val small = ByteArray(300_000) { (it % 251).toByte() }
    private val chunk = 4 * 1024 * 1024
    private val requests = CopyOnWriteArrayList<String?>()
    private lateinit var server: ServerSocket
    private lateinit var dir: File

    @Volatile private var etag = "\"v1\""
    @Volatile private var changedEtagForChunks = false
    @Volatile private var failChunkOne = false
    @Volatile private var releaseChunkOne = CountDownLatch(0)

    @Before fun setUp() {
        dir = Files.createTempDirectory("downloader-parallel").toFile()
        server = ServerSocket(0)
        Thread {
            while (!server.isClosed) {
                val socket = try { server.accept() } catch (_: Exception) { break }
                Thread { runCatching { handle(socket) } }.apply { isDaemon = true }.start()
            }
        }.apply { isDaemon = true }.start()
    }

    @After fun tearDown() {
        releaseChunkOne.countDown()
        server.close()
        dir.deleteRecursively()
    }

    private fun handle(socket: Socket) = socket.use { s ->
        val input = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val path = input.readLine() ?: return@use
        var range: String? = null
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(':').trim()
        }
        requests.add(range)
        val payload = if ("/small" in path) small else data
        val out = s.getOutputStream()
        val spec = range?.removePrefix("bytes=")
        if (spec == null) {
            out.write(("HTTP/1.1 200 OK\r\nETag: $etag\r\nContent-Length: ${payload.size}\r\n" +
                "Connection: close\r\n\r\n").toByteArray())
            out.write(payload)
            out.flush()
            return@use
        }
        val first = spec.substringBefore('-').toInt()
        val last = if (spec.endsWith("-")) payload.size - 1 else minOf(spec.substringAfter('-').toInt(), payload.size - 1)
        if (failChunkOne && first == chunk && last == 2 * chunk - 1) {
            releaseChunkOne.await(15, TimeUnit.SECONDS)
            return@use
        }
        val tag = if (changedEtagForChunks && range != "bytes=0-0") "\"v2\"" else etag
        val length = last - first + 1
        out.write(("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $first-$last/${payload.size}\r\n" +
            "ETag: $tag\r\nContent-Length: $length\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(payload, first, length)
        out.flush()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (runCatching(condition).getOrDefault(false)) return true
            Thread.sleep(20)
        }
        return false
    }

    @Test fun largeAssetIsFetchedInRangesAndVerifies() {
        val url = "http://127.0.0.1:${server.localPort}/big"
        val target = File(dir, "rootfs.img")
        val progress = CopyOnWriteArrayList<Float>()

        assertTrue(Downloader.downloadCandidates(url, listOf(url), target, true, sha256(data), null) { progress.add(it) })
        assertArrayEquals(data, target.readBytes())
        val chunkRanges = requests.filter { it != null && it != "bytes=0-0" }.toSet()
        assertEquals(setOf("bytes=0-4194303", "bytes=4194304-8388607", "bytes=8388608-8999999"), chunkRanges)
        assertEquals(1f, progress.last())
        assertFalse(File(target.path + ".chunks").exists())
        assertFalse(File(target.path + ".resume.properties").exists())
    }

    @Test fun failedChunkKeepsCompletedChunksAndResumesOnlyTheRest() {
        val url = "http://127.0.0.1:${server.localPort}/big"
        val target = File(dir, "rootfs.img")
        val sha = sha256(data)
        val journal = File(target.path + ".chunks")
        failChunkOne = true
        releaseChunkOne = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val first = executor.submit<Boolean> { Downloader.downloadCandidates(url, listOf(url), target, true, sha, null) }
            assertTrue("chunks 0 and 2 are recorded before the failing chunk gives up",
                waitUntil(15_000) { journal.isFile && journal.readLines().toSet().containsAll(listOf("0", "2")) })
            releaseChunkOne.countDown()
            assertFalse("the failed chunk fails the attempt", first.get(20, TimeUnit.SECONDS))
        } finally {
            executor.shutdownNow()
        }
        assertEquals(data.size.toLong(), target.length())
        assertEquals(setOf("0", "2"), journal.readLines().filter { it.isNotEmpty() }.toSet())

        failChunkOne = false
        requests.clear()
        assertTrue(Downloader.downloadCandidates(url, listOf(url), target, true, sha, null))
        assertArrayEquals(data, target.readBytes())
        assertEquals("only the missing chunk is requested", listOf<String?>("bytes=$chunk-${2 * chunk - 1}"), requests.toList())
        assertFalse(journal.exists())
        assertFalse(File(target.path + ".resume.properties").exists())
    }

    @Test fun aChangedValidatorDuringRangesFallsBackToASingleStream() {
        val url = "http://127.0.0.1:${server.localPort}/big"
        val target = File(dir, "rootfs.img")
        changedEtagForChunks = true

        assertTrue(Downloader.downloadCandidates(url, listOf(url), target, true, sha256(data), null))
        assertArrayEquals(data, target.readBytes())
        assertEquals("the fallback is a plain GET without a range", null, requests.last())
        assertFalse(File(target.path + ".chunks").exists())
        assertFalse(File(target.path + ".resume.properties").exists())
    }

    @Test fun smallAssetsAreNotSplitIntoRanges() {
        val url = "http://127.0.0.1:${server.localPort}/small"
        val target = File(dir, "small.bin")

        assertTrue(Downloader.downloadCandidates(url, listOf(url), target, true, sha256(small), null))
        assertArrayEquals(small, target.readBytes())
        assertEquals(listOf<String?>("bytes=0-0", null), requests.toList())
    }
}
