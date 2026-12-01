package com.istudio.code

import android.media.browse.MediaBrowser
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.AndroidExternalSurface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.istudio.code.ui.theme.MediaPlayerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MediaPlayerTheme {
                Surface {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        VideoSurface(
                            modifier = Modifier.fillMaxWidth().aspectRatio(16.0f/9.0f)
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun VideoSurface(
    modifier: Modifier = Modifier,
    player: ExoPlayer = rememberExoPlayer()
) {
    AndroidExternalSurface(
        modifier = modifier
    ) {
        onSurface { surface, width, height ->
            player.setVideoSurface(surface)
            // Here the surface is ready: We tell ExoPlayer that the surface is ready
            surface.onDestroyed {
                // Here the surface is destroyed:  We tell ExoPlayer that the surface is destroyed
                player.setVideoSurface(null)
            }
        }
    }
}

@Composable
fun rememberExoPlayer(): ExoPlayer {
    val streamUrl = "https://storage.googleapis.com/wvmedia/clear/h264/tears/tears.mpd"
    val context = LocalContext.current
    return remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(streamUrl))
            prepare()
            playWhenReady = true
        }
    }
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    MediaPlayerTheme {
    }
}