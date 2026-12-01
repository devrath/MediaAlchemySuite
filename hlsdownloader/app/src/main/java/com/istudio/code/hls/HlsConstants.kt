package com.istudio.code.hls

/**
 * App-level HLS download settings.
 */
object HlsConstants {
    /**
     * When a master playlist lists multiple variants, prefer the one with the
     * highest BANDWIDTH attribute instead of the first entry.
     */
    const val PREFER_HIGHEST_BANDWIDTH_VARIANT: Boolean = true
}
