package com.istudio.code.hls

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        val segmentUris = mediaBody.lineSequence()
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
            val extension = uri.substringAfterLast('.', "ts").substringBefore('?')
            val localName = "%03d.%s".format(index, extension.ifEmpty { "ts" })
            val target = File(outputDir, localName)
            fetchToFile(absolute, target)
            localNames += localName
            onProgress(index + 1, segmentUris.size)
        }

        val rewritten = PlaylistRewriter.rewrite(mediaBody, localNames)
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
}
