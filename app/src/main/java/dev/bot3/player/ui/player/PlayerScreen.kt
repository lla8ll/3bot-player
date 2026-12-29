package dev.bot3.player.ui.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.bot3.player.AppContainer
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.data.xtream.ContentType
import dev.bot3.player.data.xtream.XtreamUrls
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Full-screen playback with the remote. Progress is written to the local
 * library every few seconds so VOD / episodes can resume later; live streams
 * are recorded with no resume point.
 */
@Composable
fun PlayerScreen(
    container: AppContainer,
    target: PlaybackTarget,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val credentials = container.sessionRepository.currentCredentials()
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    LaunchedEffect(target.key) {
        if (credentials == null) {
            errorMessage = "انتهت الجلسة — سجّل الدخول من جديد"
            return@LaunchedEffect
        }
        val url = XtreamUrls.forTarget(credentials, target)
        val history = container.libraryRepository.historyEntry(target)
        val resumeMs = history?.resumablePositionMs ?: 0
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(target.name).build())
            .build()
        player.setMediaItem(mediaItem)
        player.prepare()
        if (resumeMs > 0 && target.type != ContentType.LIVE) {
            player.seekTo(resumeMs)
        }
        // Record the initial watch entry right away (history lists it even before progress ticks).
        container.libraryRepository.recordProgress(
            target,
            positionMs = resumeMs,
            durationMs = history?.durationMs ?: 0
        )
    }

    // Periodic progress persistence (resume support).
    LaunchedEffect(target.key) {
        while (isActive) {
            delay(5_000)
            if (player.playbackState != Player.STATE_IDLE) {
                val duration = if (player.duration > 0) player.duration else 0
                container.libraryRepository.recordProgress(
                    target,
                    positionMs = player.currentPosition,
                    durationMs = duration
                )
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                errorMessage = "تعذّر تشغيل البث: ${error.message ?: "خطأ في المشغّل"}"
            }
        }
        player.addListener(listener)
        onDispose {
            // Final progress write before releasing (values captured synchronously).
            val finalPosition = player.currentPosition
            val finalDuration = if (player.duration > 0) player.duration else 0
            kotlinx.coroutines.MainScope().launch {
                container.libraryRepository.recordProgress(target, finalPosition, finalDuration)
            }
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_UP &&
                    (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK ||
                        event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ESCAPE)
                ) {
                    onBack()
                    true
                } else {
                    false
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (errorMessage != null) {
            Text(
                text = errorMessage!!,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center).padding(32.dp)
            )
        }
    }
}
