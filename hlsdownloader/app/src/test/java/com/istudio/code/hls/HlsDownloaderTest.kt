package com.istudio.code.hls

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HlsDownloaderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun download_mediaPlaylist_writesIndexAndSegments() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXTINF:10.0,
                seg0.ts
                #EXTINF:10.0,
                /abs/seg1.ts
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("AAA"))
        server.enqueue(MockResponse().setBody("BBB"))
        server.start()

        try {
            val base = server.url("/vod/media.m3u8").toString()
            val outputDir = tempFolder.newFolder("out")
            val result = HlsDownloader().download(base, outputDir)

            assertEquals(2, result.segmentCount)
            assertEquals(File(outputDir, "index.m3u8"), result.localPlaylistFile)
            assertTrue(result.localPlaylistFile.exists())
            assertEquals("AAA", File(outputDir, "000.ts").readText())
            assertEquals("BBB", File(outputDir, "001.ts").readText())
            val playlist = result.localPlaylistFile.readText()
            assertTrue(playlist.contains("000.ts"))
            assertTrue(playlist.contains("001.ts"))
            assertTrue(!playlist.contains("seg0.ts") || playlist.lines().none { it.trim() == "seg0.ts" })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun download_masterPlaylist_picksFirstVariant() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXT-X-STREAM-INF:BANDWIDTH=800000
                variants/low.m3u8
                #EXT-X-STREAM-INF:BANDWIDTH=1400000
                variants/high.m3u8
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXTINF:4.0,
                a.ts
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("SEG"))
        server.start()

        try {
            val masterUrl = server.url("/master.m3u8").toString()
            val outputDir = tempFolder.newFolder("master-out")
            val result = HlsDownloader().download(masterUrl, outputDir)

            assertEquals(1, result.segmentCount)
            assertEquals("SEG", File(outputDir, "000.ts").readText())
            val recorded = server.takeRequest().path
            assertEquals("/master.m3u8", recorded)
            assertEquals("/variants/low.m3u8", server.takeRequest().path)
            assertEquals("/variants/a.ts", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun download_queryStringSegment_usesSafeLocalExtension() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXTINF:10.0,
                seg.ts?token=abc
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("DATA"))
        server.start()

        try {
            val outputDir = tempFolder.newFolder("query-out")
            val result = HlsDownloader().download(server.url("/media.m3u8").toString(), outputDir)
            assertEquals(1, result.segmentCount)
            assertTrue(File(outputDir, "000.ts").exists())
            assertEquals("DATA", File(outputDir, "000.ts").readText())
            assertTrue(result.localPlaylistFile.readText().contains("000.ts"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun download_extXMap_downloadsInitAndRewritesPlaylist() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXT-X-MAP:URI="init.mp4"
                #EXTINF:2.0,
                seg1.m4s
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("INIT"))
        server.enqueue(MockResponse().setBody("SEG"))
        server.start()

        try {
            val outputDir = tempFolder.newFolder("map-out")
            val result = HlsDownloader().download(server.url("/fmp4/media.m3u8").toString(), outputDir)
            assertEquals("INIT", File(outputDir, "init.mp4").readText())
            assertEquals("SEG", File(outputDir, "000.m4s").readText())
            val playlist = result.localPlaylistFile.readText()
            assertTrue(playlist.contains("#EXT-X-MAP:URI=\"init.mp4\""))
            assertTrue(playlist.contains("000.m4s"))
            assertEquals("/fmp4/media.m3u8", server.takeRequest().path)
            assertEquals("/fmp4/init.mp4", server.takeRequest().path)
            assertEquals("/fmp4/seg1.m4s", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun download_failedSegment_throws() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXTINF:10.0,
                missing.ts
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setResponseCode(404))
        server.start()

        try {
            val url = server.url("/media.m3u8").toString()
            val outputDir = tempFolder.newFolder("fail-out")
            try {
                HlsDownloader().download(url, outputDir)
                fail("Expected download to throw on 404 segment")
            } catch (_: Exception) {
                // expected
            }
            assertTrue(!File(outputDir, "index.m3u8").exists())
        } finally {
            server.shutdown()
        }
    }
}
