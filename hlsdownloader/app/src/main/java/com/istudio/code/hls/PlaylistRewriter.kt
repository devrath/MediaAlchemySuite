package com.istudio.code.hls

object PlaylistRewriter {
    fun rewrite(playlistBody: String, localSegmentNames: List<String>): String {
        var segmentIndex = 0
        return playlistBody.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                line
            } else {
                require(segmentIndex < localSegmentNames.size) {
                    "More segment URI lines than local names"
                }
                localSegmentNames[segmentIndex++]
            }
        }.let { rewritten ->
            require(segmentIndex == localSegmentNames.size) {
                "Fewer segment URI lines than local names"
            }
            rewritten
        }
    }
}
