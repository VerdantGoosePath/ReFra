package com.dot.gallery.core.presentation.components

import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.settings.SettingsKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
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
    if (config.mode == GridVideoMode.FRAMES) {
        GridVideoFramePreview(uri, config, fit, modifier)
        return
    }
    val player = remember(uri) { ExoPlayer.Builder(context).build().apply { volume = 0f } }
    var ready by remember(player) { mutableStateOf(false) }
    var rendered by remember(player) { mutableStateOf(false) }
    var videoSize by remember(player) { mutableStateOf(VideoSize.UNKNOWN) }
    val fade = remember(player) { Animatable(1f) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) ready = true }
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


/** Decode only display-sized frames. One retriever per active cell, not per frame. */
@Composable
private fun GridVideoFramePreview(uri: Uri, config: GridVideoAutoplay, fit: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val allowBlur by rememberPreference(SettingsKeys.allowBlur)
    BoxWithConstraints(modifier) {
        val width = with(LocalDensity.current) { maxWidth.roundToPx() }.coerceIn(1, 1024)
        val height = with(LocalDensity.current) { maxHeight.roundToPx() }.coerceIn(1, 1024)
        var image by remember(uri, width, height) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        var transitionStart by remember(uri) { mutableIntStateOf(0) }
        val blur = remember { Animatable(0f) }
        LaunchedEffect(transitionStart, allowBlur, config) {
            if (transitionStart > 0 && allowBlur && config.frameTransition) {
                blur.snapTo(4f)
                blur.animateTo(0f, tween(config.transitionMillis().coerceAtLeast(1)))
            } else blur.snapTo(0f)
        }
        LaunchedEffect(uri, config, width, height) {
            val retriever = MediaMetadataRetriever()
            try {
                val duration = withContext(Dispatchers.IO) {
                    retriever.setDataSource(context, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                }
                if (duration <= 0) return@LaunchedEffect
                val plan = config.plan(duration)
                var position = plan.start
                while (isActive) {
                    val frame = withContext(Dispatchers.IO) {
                        retriever.getScaledFrameAtTime(position * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, width, height)
                    }
                    if (frame != null) {
                        image = frame.asImageBitmap()
                        transitionStart++
                    }
                    delay((config.frameHold.coerceIn(0.5f, 10f) * 1000).toLong())
                    position = plan.next(position)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the thumbnail when this file's codec cannot supply a preview.
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { runCatching { retriever.release() } }
            }
        }
        val content: @Composable (androidx.compose.ui.graphics.ImageBitmap?) -> Unit = { bitmap ->
            if (bitmap != null) Image(bitmap, contentDescription = null,
                modifier = Modifier.fillMaxSize().then(if (allowBlur && blur.value > 0f) Modifier.blur(blur.value.dp) else Modifier),
                contentScale = if (fit) ContentScale.Fit else ContentScale.Crop)
        }
        if (config.frameTransition) Crossfade(image, animationSpec = tween(config.transitionMillis()), label = "grid video frame", content = content)
        else content(image)
    }
}
