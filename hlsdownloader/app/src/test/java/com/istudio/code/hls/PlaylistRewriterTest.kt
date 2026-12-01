package com.istudio.code.hls

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistRewriterTest {
    @Test
    fun rewrite_replacesSegmentUrisWithLocalNames_keepsTags() {
        val body = """
            #EXTM3U
            #EXTINF:10.0,
            https://cdn.example/seg0.ts
            #EXTINF:10.0,
            seg1.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val out = PlaylistRewriter.rewrite(body, listOf("000.ts", "001.ts"))
        assertTrue(out.contains("#EXTINF:10.0,"))
        assertTrue(out.contains("000.ts"))
        assertTrue(out.contains("001.ts"))
        assertFalse(out.contains("https://cdn.example/seg0.ts"))
        assertFalse(out.lines().filter { !it.startsWith("#") && it.isNotBlank() }.any { it == "seg1.ts" })
    }
}
