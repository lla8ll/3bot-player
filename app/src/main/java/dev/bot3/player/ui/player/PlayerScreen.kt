package dev.bot3.player.ui.player

import dev.bot3.player.data.xtream.EpisodeRequest
import androidx.media3.datasource.HttpDataSource
import android.view.KeyEvent
import android.view.LayoutInflater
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
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.bot3.player.AppContainer
import dev.bot3.player.R
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.data.xtream.ContentType
import dev.bot3.player.data.xtream.XtreamUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Full-screen playback with the remote. Progress is written to the local
 * library every few seconds so VOD / episodes can resume later; live streams
 * are recorded with no resume point.
 */
// Media3 does not guarantee source compatibility for the decoder fallback,
// custom data source and TV view APIs. Keep the opt-in confined to playback.
@OptIn(UnstableApi::class)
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

    val url = remember(target, credentials) {
        credentials?.let { runCatching { XtreamUrls.forTarget(it, target) }.getOrNull() }
    }
    if (url == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Text(if (credentials == null) "انتهت الجلسة" else "اختر حلقة من قائمة المواسم", color = Color.White)
        }
        return
    }
    val player = remember(url) {
        // v0.1.1 playback hardening for the owner's Xiaomi (Amlogic) TV box:
        // - OkHttp data source: follows the panel's redirects when fetching
        //   media files (the default data source dropped them, which showed
        //   up as a bare "Source error" on series episodes) and sends the
        //   app's user agent.
        // - Decoder fallback: if the hardware decoder cannot render a
        //   stream, ExoPlayer retries with another decoder instead of
        //   playing audio over a solid blue picture (live + movies in v0.1.0).
        val httpClient = dev.bot3.player.data.xtream.XtreamApiClient.defaultClient.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .apply {
                if (target.type == ContentType.SERIES) addInterceptor(EpisodeRequest(url))
            }
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "3botPlayer/0.1 (Android TV)")
                        .build()
                )
            }
            .build()
        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(OkHttpDataSource.Factory(httpClient))
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply { playWhenReady = true }
    }

    LaunchedEffect(target.key) {
        val history = container.libraryRepository.historyEntry(target)
        val resumeMs = history?.resumablePositionMs ?: 0
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(target.name).build())
            .build()
        // Room may complete on a database worker. All player calls belong to the main looper.
        withContext(Dispatchers.Main) {
            if (resumeMs > 0 && target.type != ContentType.LIVE) player.setMediaItem(mediaItem, resumeMs)
            else player.setMediaItem(mediaItem)
            player.prepare()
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
            val progress = withContext(Dispatchers.Main) {
                if (player.playbackState != Player.STATE_READY) null
                else player.currentPosition to player.duration.coerceAtLeast(0L)
            }
            if (progress != null) {
                container.libraryRepository.recordProgress(target, progress.first, progress.second)
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                errorMessage = "تعذّر تشغيل البث: ${describePlaybackError(error)}"
            }
        }
        player.addListener(listener)
        onDispose {
            // Final progress write before releasing (values captured synchronously).
            val finalPosition = player.currentPosition
            val finalDuration = if (player.duration > 0) player.duration else 0
            if (finalPosition > 0 || player.playbackState == Player.STATE_READY) {
                kotlinx.coroutines.MainScope().launch {
                    container.libraryRepository.recordProgress(target, finalPosition, finalDuration)
                }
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
                // Inflated from XML: in Media3 1.4.1 the surface type can
                // only be set as a layout attribute (no public setter; the
                // SURFACE_TYPE_* constants are private). TextureView avoids
                // the hardware overlay path that rendered a solid blue
                // picture (audio only) for live channels and movies on the
                // owner's box in v0.1.0.
                (LayoutInflater.from(ctx).inflate(R.layout.view_player, null) as PlayerView).apply {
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

private fun describePlaybackError(error: PlaybackException): String {
    val status = generateSequence(error.cause) { it.cause }
        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
    return if (status == null) error.errorCodeName else "HTTP $status — ${error.errorCodeName}"
}
