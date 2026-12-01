package com.istudio.code.hls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class PlaySource {
    Remote,
    Local,
}

data class HlsUiState(
    val url: String = HlsViewModel.DEFAULT_URL,
    val status: String = "Ready",
    val isDownloading: Boolean = false,
    val hasLocalCopy: Boolean = false,
    val playSource: PlaySource? = null,
)

class HlsViewModel(
    private val localDir: File,
    private val downloader: HlsDownloader = HlsDownloader(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HlsUiState(hasLocalCopy = File(localDir, "index.m3u8").exists())
    )
    val uiState: StateFlow<HlsUiState> = _uiState.asStateFlow()

    fun updateUrl(url: String) {
        _uiState.update { it.copy(url = url) }
    }

    fun playRemote() {
        val url = _uiState.value.url.trim()
        if (url.isEmpty()) {
            _uiState.update { it.copy(status = "Enter an HLS URL first") }
            return
        }
        _uiState.update {
            it.copy(url = url, status = "Playing remote…", playSource = PlaySource.Remote)
        }
    }

    fun playLocal() {
        val index = File(localDir, "index.m3u8")
        if (!index.exists()) {
            _uiState.update {
                it.copy(
                    status = "No local download available. Download first.",
                    playSource = null,
                    hasLocalCopy = false,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                status = "Playing local…",
                playSource = PlaySource.Local,
                hasLocalCopy = true,
            )
        }
    }

    fun download() {
        val url = _uiState.value.url.trim()
        if (url.isEmpty()) {
            _uiState.update { it.copy(status = "Enter an HLS URL first") }
            return
        }
        if (_uiState.value.isDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    url = url,
                    isDownloading = true,
                    status = "Downloading…",
                    playSource = null,
                )
            }
            val stagingDir = File(localDir.parentFile ?: localDir, "${localDir.name}.staging")
            try {
                if (stagingDir.exists()) {
                    stagingDir.deleteRecursively()
                }
                stagingDir.mkdirs()
                val result = downloader.download(url, stagingDir) { downloaded, total ->
                    _uiState.update {
                        it.copy(status = "Downloading $downloaded/$total…")
                    }
                }
                if (localDir.exists()) {
                    localDir.deleteRecursively()
                }
                if (!stagingDir.renameTo(localDir)) {
                    stagingDir.copyRecursively(localDir, overwrite = true)
                    stagingDir.deleteRecursively()
                }
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        hasLocalCopy = true,
                        status = "Downloaded ${result.segmentCount} segments",
                    )
                }
            } catch (e: Exception) {
                stagingDir.deleteRecursively()
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        hasLocalCopy = File(localDir, "index.m3u8").exists(),
                        status = "Download failed: ${e.message ?: e::class.java.simpleName}",
                    )
                }
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun onPlayerReady(player: ExoPlayer) {
        // Player is owned by the Compose screen; hook reserved for future controls.
    }

    fun reportPlaybackError(message: String) {
        _uiState.update {
            it.copy(status = "Playback error: $message", playSource = null)
        }
    }

    fun clearPlayRequest() {
        _uiState.update { it.copy(playSource = null) }
    }

    fun localPlaylistFile(): File = File(localDir, "index.m3u8")

    companion object {
        const val DEFAULT_URL = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"

        fun factory(filesDir: File): ViewModelProvider.Factory {
            val localDir = File(filesDir, "hls/default")
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HlsViewModel(localDir = localDir) as T
                }
            }
        }
    }
}
