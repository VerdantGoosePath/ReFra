package com.dot.gallery.core.presentation.components

import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.settings.GridVideoAutoplay
import com.dot.gallery.domain.settings.GridVideoMode
import com.dot.gallery.domain.util.getUri
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(UnstableApi::class)
@Composable
actual fun GridVideoPreview(media: Media, config: GridVideoAutoplay, fit: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (!foreground) return
    val uri = remember(media) { Uri.parse(media.getUri().toString()) }
    val player = remember(uri) { ExoPlayer.Builder(context).build().apply { volume = 0f } }
    var ready by remember(player) { mutableStateOf(false) }
    var rendered by remember(player) { mutableStateOf(false) }
    var videoSize by remember(player) { mutableStateOf(VideoSize.UNKNOWN) }
    var texture by remember(player) { mutableStateOf<TextureView?>(null) }
    val fade = remember(player) { Animatable(1f) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { ready = state == Player.STATE_READY || state == Player.STATE_ENDED }
            override fun onRenderedFirstFrame() { rendered = true }
            override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }
        }
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        onDispose {
            player.removeListener(listener)
            player.clearVideoSurface()
            player.release()
        }
    }
    LaunchedEffect(player, config, ready) {
        if (!ready || player.duration <= 0) return@LaunchedEffect
        val plan = config.plan(player.duration)
        val transition = config.transitionMillis()
        var position = plan.start
        player.seekTo(position)
        player.playWhenReady = config.mode != GridVideoMode.FRAMES
        while (isActive) {
            when (config.mode) {
                GridVideoMode.START, GridVideoMode.POSITION -> {
                    delay(150)
                    if (player.playbackState == Player.STATE_ENDED) {
                        player.seekTo(plan.start)
                        player.play()
                    }
                    continue
                }
                GridVideoMode.CLIPS -> {
                    delay(75)
                    if (player.currentPosition < position + plan.clip && player.playbackState != Player.STATE_ENDED) continue
                }
                GridVideoMode.FRAMES -> delay((config.frameHold.coerceIn(0.5f, 10f) * 1000).toLong())
            }
            if (transition > 0) fade.animateTo(0f, tween(transition / 2))
            position = plan.next(position)
            player.seekTo(position)
            player.playWhenReady = config.mode != GridVideoMode.FRAMES
            if (transition > 0) fade.animateTo(1f, tween(transition - transition / 2)) else fade.snapTo(1f)
        }
    }
    AndroidView(
        factory = { TextureView(it).also { view ->
            texture = view
            player.setVideoTextureView(view)
        } },
        modifier = modifier.graphicsLayer { alpha = if (rendered) fade.value else 0f },
        update = { view ->
            fun transform() {
                if (view.width <= 0 || view.height <= 0 || videoSize.width <= 0 || videoSize.height <= 0) return
                val ratio = videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio / videoSize.height
                val viewport = view.width.toFloat() / view.height
                val sx = if (fit) minOf(1f, ratio / viewport) else maxOf(1f, ratio / viewport)
                val sy = if (fit) minOf(1f, viewport / ratio) else maxOf(1f, viewport / ratio)
                view.setTransform(Matrix().apply { setScale(sx, sy, view.width / 2f, view.height / 2f) })
            }
            transform()
            if (view.width == 0) view.post { transform() }
        },
    )
}
