package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.data.model.MediaMetadataState
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.model.MediaItem
import com.dot.gallery.domain.model.MosaicDisplayItem
import com.dot.gallery.domain.settings.SettingsKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.roundToInt

/** Limit degenerate panoramas/strips to practical cell sizes. Fit preserves the full image. */
fun mosaicLayoutRatio(ratio: Float): Float =
    if (ratio.isFinite() && ratio > 0f) ratio.coerceIn(0.12f, 8f) else 1f

/** Actual-aspect zoom levels use a target row ratio, not a literal column count. */
internal fun actualMosaicTarget(level: Int): Float = when (level.coerceIn(0, 6)) {
    6 -> 4f
    5 -> 3.7f
    4 -> 3.3f
    3 -> 2.8f
    2 -> 2.1f
    1 -> 1.4f
    else -> 0.85f
}

/**
 * Partition consecutive media into justified rows, minimizing deviation from a target height.
 * Dynamic programming balances the section and its tail with bounded lookahead. A candidate
 * row must keep its narrowest thumbnail large enough even when the row is not full width.
 */
/** Width floor is relative to the viewport: at most three portrait thumbnails at the
 * smallest zoom, and progressively fewer at larger zoom stops. */
private fun mosaicMinimumWidth(level: Int): Float = when (level.coerceIn(0, 6)) {
    6 -> 0.26f
    5 -> 0.28f
    4 -> 0.30f
    3 -> 0.34f
    2 -> 0.40f
    1 -> 0.51f
    else -> 0.65f
}

fun justifiedMosaicRowSizes(aspectRatios: List<Float>, columns: Int): List<Int> {
    val n = aspectRatios.size
    val target = actualMosaicTarget(columns).toDouble()
    val minFraction = mosaicMinimumWidth(columns).toDouble()
    val limit = (1.0 / minFraction).toInt().coerceAtLeast(1)
    val cost = DoubleArray(n + 1) { Double.POSITIVE_INFINITY }
    val next = IntArray(n)
    cost[n] = 0.0
    for (start in n - 1 downTo 0) {
        var sum = 0.0
        var narrowest = Double.POSITIVE_INFINITY
        for (end in start until minOf(n, start + limit)) {
            val ratio = mosaicLayoutRatio(aspectRatios[end]).toDouble()
            sum += ratio
            narrowest = minOf(narrowest, ratio)
            // Never pack tiny cells into a row merely to justify its width.
            val narrowestWidthFraction = narrowest * minOf(1.0 / sum, 2.0 / target)
            if (end > start && (sum > target * 1.35 || narrowestWidthFraction < minFraction)) break
            val logHeight = ln(target / sum)
            val rowCost = logHeight * logHeight + 0.025 +
                (if (sum < target * 0.5) 2.0 else 0.0) +
                (if (end == start && sum < target * 0.75) 0.5 else 0.0)
            val candidate = rowCost + cost[end + 1]
            if (candidate < cost[start]) {
                cost[start] = candidate
                next[start] = end + 1
            }
        }
    }
    return buildList {
        var i = 0
        while (i < n) {
            val end = next[i]
            add(end - i)
            i = end
        }
    }
}

/** The grid and month scroller consume the same immutable plan and therefore the same indices. */
@Composable
fun <T : Media> rememberMosaicDisplayPlan(
    mappedData: List<MediaItem<T>>,
    allowHeaders: Boolean,
    columns: Int,
    metadataState: State<MediaMetadataState>,
): State<List<MosaicDisplayItem<T>>?> {
    val actual = rememberPreference(SettingsKeys.mosaicActualAspectRatio).value
    val items = remember(mappedData, allowHeaders) {
        if (allowHeaders) mappedData else mappedData.filter { it is MediaItem.MediaViewItem<*> }
    }
    val media = remember(items, actual) {
        if (actual) items.mapNotNull { (it as? MediaItem.MediaViewItem<T>)?.media } else emptyList()
    }
    val dimensions = rememberMosaicMediaAspectRatios(media, actual)
    // Keep the last coherent plan (including the scroller's index space) visible
    // while a new list or pinch size is being planned. Only the initial open waits.
    val plan = if (actual) remember { mutableStateOf<List<MosaicDisplayItem<T>>?>(null) }
        else remember(items, columns) { mutableStateOf<List<MosaicDisplayItem<T>>?>(buildMosaicDisplayItems(items, columns)) }
    val resolved = dimensions.value
    LaunchedEffect(plan, items, columns, actual, resolved) {
        if (actual && resolved != null) {
            // Snapshot once per new list/column count, not when metadata indexing emits updates
            // or when lazy cells enter the viewport.
            val metadata = metadataState.value
            plan.value = withContext(Dispatchers.Default) {
                val ratios = HashMap<Long, Float>(resolved)
                for (item in media) if (item.id !in ratios) {
                    val info = metadata.metadataMap[item.id] ?: continue
                    val width = info.videoWidth?.takeIf { it > 0 } ?: info.imageWidth
                    val height = info.videoHeight?.takeIf { it > 0 } ?: info.imageHeight
                    if (width > 0 && height > 0) ratios[item.id] = width.toFloat() / height
                }
                buildMosaicDisplayItems(items, columns, true, ratios)
            }
        }
    }
    return plan
}

/** Pixel-exact shared geometry for measuring a row and hit-testing drag selection. */
data class JustifiedMosaicGeometry(
    val height: Int,
    val start: Int,
    val widths: List<Int>,
    val gap: Int,
) {
    fun cellAt(x: Float): Int? {
        var left = start
        widths.forEachIndexed { i, width ->
            if (x >= left && x < left + width) return i
            left += width + gap
        }
        return null
    }
}

fun justifiedMosaicGeometry(width: Int, gapPx: Int, aspectRatios: List<Float>, columns: Int): JustifiedMosaicGeometry {
    if (width <= 0 || aspectRatios.isEmpty()) return JustifiedMosaicGeometry(0, 0, emptyList(), 0)
    val n = aspectRatios.size
    val gap = gapPx.coerceIn(0, if (n > 1) ((width - n).coerceAtLeast(0) / (n - 1)) else 0)
    val gutters = gap * (n - 1)
    val available = width - gutters
    val ratios = aspectRatios.map(::mosaicLayoutRatio)
    val sum = ratios.sum()
    // Narrow tails use a bounded height and stay aligned to the start.
    val idealHeight = available / sum
    val heightLimit = width * (2f / actualMosaicTarget(columns))
    val height = minOf(idealHeight, heightLimit).roundToInt().coerceAtLeast(if (n == 1) (width * 0.20f).roundToInt().coerceAtLeast(1) else 1)
    val usableWidth = if (idealHeight <= heightLimit) available
        else (heightLimit * sum).roundToInt().coerceIn(
            if (n == 1) (width * mosaicMinimumWidth(columns)).roundToInt().coerceIn(1, available) else minOf(n, available), available
        )
    // Cumulative rounding distributes pixels exactly; enforce nonzero widths on real screens.
    val minWidth = if (usableWidth >= n) 1 else 0
    var used = 0
    var cumulative = 0f
    val widths = ratios.mapIndexed { i, ratio ->
        cumulative += ratio
        val boundary = if (i == n - 1) usableWidth
            else (usableWidth * cumulative / sum).roundToInt().coerceIn(
                used + minWidth, usableWidth - (n - i - 1) * minWidth
            )
        (boundary - used).also { used = boundary }
    }
    return JustifiedMosaicGeometry(height, 0, widths, gap)
}
