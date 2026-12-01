package com.istudio.code.hls

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@Composable
fun HlsPlayerScreen(
    modifier: Modifier = Modifier,
    viewModel: HlsViewModel = viewModel(
        factory = HlsViewModel.factory(LocalContext.current.applicationContext.filesDir)
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().also { viewModel.onPlayerReady(it) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                viewModel.reportPlaybackError(error.message ?: error.errorCodeName)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(state.playSource) {
        when (state.playSource) {
            PlaySource.Remote -> {
                player.setMediaItem(MediaItem.fromUri(state.url))
                player.prepare()
                player.playWhenReady = true
                viewModel.clearPlayRequest()
            }
            PlaySource.Local -> {
                val uri: Uri = viewModel.localPlaylistFile().toUri()
                player.setMediaItem(MediaItem.fromUri(uri))
                player.prepare()
                player.playWhenReady = true
                viewModel.clearPlayRequest()
            }
            null -> Unit
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = state.url,
            onValueChange = viewModel::updateUrl,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("HLS URL") },
            singleLine = true,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = viewModel::playRemote,
                modifier = Modifier.weight(1f),
                enabled = !state.isDownloading,
            ) {
                Text("Play Remote")
            }
            Button(
                onClick = viewModel::download,
                modifier = Modifier.weight(1f),
                enabled = !state.isDownloading,
            ) {
                Text(if (state.isDownloading) "…" else "Download")
            }
            Button(
                onClick = viewModel::playLocal,
                modifier = Modifier.weight(1f),
                enabled = !state.isDownloading,
            ) {
                Text("Play Local")
            }
        }

        Text(text = state.status)

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    this.player = player
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
        )
    }
}
