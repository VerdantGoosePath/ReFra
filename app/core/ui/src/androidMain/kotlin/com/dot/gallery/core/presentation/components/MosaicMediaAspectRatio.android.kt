package com.dot.gallery.core.presentation.components

import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.util.getUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private data class DimensionKey(val uri: Uri, val timestamp: Long, val size: Long)
private val ratioCache = LruCache<DimensionKey, Float>(20_000)

@Composable
actual fun rememberMosaicMediaAspectRatios(media: List<Media>, enabled: Boolean): State<Map<Long, Float>?> {
    val resolver = LocalContext.current.contentResolver
    val result = remember(media, enabled, resolver) { mutableStateOf<Map<Long, Float>?>(if (enabled) null else emptyMap()) }
    LaunchedEffect(result) {
        if (enabled) result.value = withContext(Dispatchers.IO) {
            val ratios = HashMap<Long, Float>()
            val pending = HashMap<Uri, MutableList<Pair<Media, DimensionKey>>>()
            for (item in media) {
                ensureActive()
                val uri = runCatching { item.getUri() }.getOrNull() ?: continue
                if (uri.authority != MediaStore.AUTHORITY) continue
                val key = DimensionKey(uri, item.timestamp, item.size)
                val cached = ratioCache.get(key)
                if (cached != null) {
                    if (cached > 0f) ratios[item.id] = cached
                    continue
                }
                if (uri.lastPathSegment?.toLongOrNull() == null) continue
                val parent = uri.buildUpon().path(uri.path?.substringBeforeLast('/')).build()
                pending.getOrPut(parent) { ArrayList() }.add(item to key)
            }
            for ((parent, group) in pending) for (batch in group.chunked(400)) {
                ensureActive()
                val byId = batch.groupBy { it.second.uri.lastPathSegment!! }
                val ids = byId.keys.toTypedArray()
                val args = ids.joinToString(",") { "?" }
                val found = HashMap<String, Float>()
                fun query(includeOrientation: Boolean): Boolean {
                    val projection = arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.WIDTH,
                        MediaStore.MediaColumns.HEIGHT,
                    ) + if (includeOrientation) arrayOf("orientation") else emptyArray<String>()
                    return runCatching {
                        resolver.query(parent, projection, "_id IN ($args)", ids, null)?.use { cursor ->
                            while (cursor.moveToNext()) {
                                val width = cursor.getInt(1)
                                val height = cursor.getInt(2)
                                if (width <= 0 || height <= 0) continue
                                val orientation = if (includeOrientation) cursor.getInt(3) else 0
                                val ratio = if (orientation == 90 || orientation == 270) height.toFloat() / width
                                    else width.toFloat() / height
                                found[cursor.getString(0)] = ratio
                            }
                            true
                        } ?: false
                    }.getOrDefault(false)
                }
                // Older/third-party MediaStore collections may omit orientation. Do not
                // discard all known widths and heights just because one column is absent.
                val success = query(true) || query(false)
                if (success) for ((id, items) in byId) {
                    val ratio = found[id] ?: 0f
                    for ((item, key) in items) {
                        // Missing rows can appear later after indexing, so cache only real dimensions.
                        if (ratio > 0f) {
                            ratioCache.put(key, ratio)
                            ratios[item.id] = ratio
                        }
                    }
                }
            }
            ratios
        }
    }
    return result
}
