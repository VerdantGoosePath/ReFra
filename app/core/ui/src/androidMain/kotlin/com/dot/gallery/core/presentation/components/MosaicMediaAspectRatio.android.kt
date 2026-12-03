package com.dot.gallery.core.presentation.components

import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.util.getUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Read the MediaStore dimensions off the UI thread, including files not yet metadata-indexed. */
@Composable
internal actual fun rememberMosaicMediaAspectRatio(media: Media, fallback: Float): Float {
    val resolver = LocalContext.current.contentResolver
    val uri = media.getUri()
    if (uri.authority != "media") return fallback
    return produceState(fallback, uri, media.timestamp, fallback) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                resolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT, "orientation"),
                    null, null, null,
                )?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val width = cursor.getInt(0)
                    val height = cursor.getInt(1)
                    if (width <= 0 || height <= 0) return@use null
                    val orientation = cursor.getInt(2)
                    val ratio = if (orientation == 90 || orientation == 270) height.toFloat() / width
                        else width.toFloat() / height
                    ratio.coerceIn(0.05f, 20f)
                }
            }.getOrNull() ?: fallback
        }
    }.value
}
