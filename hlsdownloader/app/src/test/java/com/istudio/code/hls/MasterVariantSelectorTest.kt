package com.istudio.code.hls

import org.junit.Assert.assertEquals
import org.junit.Test

class MasterVariantSelectorTest {
    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
        variants/low.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=1400000,RESOLUTION=1280x720
        variants/high.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=400000
        variants/lowest.m3u8
    """.trimIndent()

    @Test
    fun select_prefersHighestBandwidth_whenConfigured() {
        val uri = MasterVariantSelector.selectMediaPlaylistUri(
            masterBody = master,
            preferHighestBandwidth = true,
        )
        assertEquals("variants/high.m3u8", uri)
    }

    @Test
    fun select_picksFirst_whenHighestDisabled() {
        val uri = MasterVariantSelector.selectMediaPlaylistUri(
            masterBody = master,
            preferHighestBandwidth = false,
        )
        assertEquals("variants/low.m3u8", uri)
    }
}
