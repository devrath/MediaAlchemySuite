package com.istudio.code.hls

import java.io.IOException

object MasterVariantSelector {
    private val BANDWIDTH_REGEX = Regex("""BANDWIDTH=(\d+)""")

    /**
     * Picks the media-playlist URI from a master playlist body.
     * When [preferHighestBandwidth] is true, chooses the variant with the
     * largest BANDWIDTH; otherwise the first variant URI.
     */
    fun selectMediaPlaylistUri(
        masterBody: String,
        preferHighestBandwidth: Boolean = HlsConstants.PREFER_HIGHEST_BANDWIDTH_VARIANT,
    ): String {
        val variants = mutableListOf<Pair<Long, String>>()
        val lines = masterBody.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bandwidth = BANDWIDTH_REGEX.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val uri = lines.getOrNull(index + 1)?.takeIf { !it.startsWith("#") }
                    ?: throw IOException("Master playlist STREAM-INF missing URI")
                variants += bandwidth to uri
                index += 2
            } else {
                index += 1
            }
        }
        if (variants.isEmpty()) {
            throw IOException("Master playlist has no variant URI")
        }
        return if (preferHighestBandwidth) {
            variants.maxBy { it.first }.second
        } else {
            variants.first().second
        }
    }
}
