package com.istudio.code.hls

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class HlsViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun playLocal_withoutDownload_setsStatusAndNoPlaySource() = runTest(dispatcher) {
        val localDir = tempFolder.newFolder("hls-empty")
        val vm = HlsViewModel(localDir = localDir)

        vm.playLocal()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertNull(state.playSource)
        assertFalse(state.hasLocalCopy)
        assertTrue(state.status.contains("No local", ignoreCase = true) || state.status.contains("not", ignoreCase = true))
    }

    @Test
    fun download_success_setsHasLocalCopy() = runTest(dispatcher) {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """
                #EXTM3U
                #EXTINF:1.0,
                s.ts
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("SEGDATA"))
        server.start()

        try {
            val localDir = tempFolder.newFolder("hls-dl")
            val vm = HlsViewModel(localDir = localDir, downloader = HlsDownloader())
            vm.updateUrl(server.url("/media.m3u8").toString())

            vm.download()
            withTimeout(10_000) {
                while (vm.uiState.value.isDownloading ||
                    (!vm.uiState.value.hasLocalCopy &&
                        !vm.uiState.value.status.startsWith("Download failed"))
                ) {
                    delay(20)
                }
            }

            val state = vm.uiState.value
            assertTrue(state.status, state.hasLocalCopy)
            assertFalse(state.isDownloading)
            assertTrue(File(localDir, "index.m3u8").exists())
            assertEquals(null, state.playSource)
        } finally {
            server.shutdown()
        }
    }
}
