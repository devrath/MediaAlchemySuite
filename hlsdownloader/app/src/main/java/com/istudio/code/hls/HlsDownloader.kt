package com.istudio.code.hls

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

data class HlsDownloadResult(
    val localPlaylistFile: File,
    val segmentCount: Int,
)

class HlsDownloader(
    private val client: OkHttpClient = OkHttpClient(),
) {
    suspend fun download(
        playlistUrl: String,
        outputDir: File,
        onProgress: (downloaded: Int, total: Int) -> Unit = { _, _ -> },
    ): HlsDownloadResult = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val rootUrl = playlistUrl.toHttpUrl()
        val rootBody = fetchText(playlistUrl)

        val mediaUrl = if (rootBody.contains("#EXT-X-STREAM-INF")) {
            val variantLine = rootBody.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .firstOrNull()
                ?: throw IOException("Master playlist has no variant URI")
            rootUrl.resolve(variantLine)?.toString()
                ?: throw IOException("Cannot resolve variant URI: $variantLine")
        } else {
            playlistUrl
        }

        val mediaBody = if (mediaUrl == playlistUrl) rootBody else fetchText(mediaUrl)
        val mediaHttpUrl = mediaUrl.toHttpUrl()

        var workingBody = mediaBody
        val mapUri = extractMapUri(mediaBody)
        if (mapUri != null) {
            val absoluteMap = mediaHttpUrl.resolve(mapUri)?.toString()
                ?: throw IOException("Cannot resolve EXT-X-MAP URI: $mapUri")
            val initName = "init.${extensionOf(absoluteMap.toHttpUrl())}"
            fetchToFile(absoluteMap, File(outputDir, initName))
            workingBody = rewriteMapUri(workingBody, initName)
        }

        val segmentUris = workingBody.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (segmentUris.isEmpty()) {
            throw IOException("Media playlist has no segments")
        }

        val localNames = mutableListOf<String>()
        segmentUris.forEachIndexed { index, uri ->
            val absolute = mediaHttpUrl.resolve(uri)?.toString()
                ?: throw IOException("Cannot resolve segment URI: $uri")
            val extension = extensionOf(absolute.toHttpUrl())
            val localName = "%03d.%s".format(index, extension)
            val target = File(outputDir, localName)
            fetchToFile(absolute, target)
            localNames += localName
            onProgress(index + 1, segmentUris.size)
        }

        val rewritten = PlaylistRewriter.rewrite(workingBody, localNames)
        val indexFile = File(outputDir, "index.m3u8")
        indexFile.writeText(rewritten)

        HlsDownloadResult(localPlaylistFile = indexFile, segmentCount = localNames.size)
    }

    private fun fetchText(url: String): String {
        val response = client.newCall(Request.Builder().url(url).build()).execute()
        response.use {
            if (!it.isSuccessful) {
                throw IOException("HTTP ${it.code} fetching $url")
            }
            return it.body?.string() ?: throw IOException("Empty body for $url")
        }
    }

    private fun fetchToFile(url: String, target: File) {
        val response = client.newCall(Request.Builder().url(url).build()).execute()
        response.use {
            if (!it.isSuccessful) {
                throw IOException("HTTP ${it.code} fetching $url")
            }
            val bytes = it.body?.bytes() ?: throw IOException("Empty body for $url")
            target.writeBytes(bytes)
        }
    }

    companion object {
        private val MAP_URI_REGEX = Regex("""#EXT-X-MAP:.*URI="([^"]+)"""")

        fun extractMapUri(playlistBody: String): String? =
            MAP_URI_REGEX.find(playlistBody)?.groupValues?.get(1)

        fun rewriteMapUri(playlistBody: String, localInitName: String): String =
            playlistBody.lineSequence().joinToString("\n") { line ->
                val match = MAP_URI_REGEX.find(line)
                if (match != null) {
                    line.replace(match.groupValues[1], localInitName)
                } else {
                    line
                }
            }

        fun extensionOf(url: HttpUrl): String {
            val last = url.pathSegments.lastOrNull { it.isNotEmpty() }.orEmpty()
            val ext = last.substringAfterLast('.', missingDelimiterValue = "")
            return ext.ifEmpty { "ts" }
        }
    }
}
