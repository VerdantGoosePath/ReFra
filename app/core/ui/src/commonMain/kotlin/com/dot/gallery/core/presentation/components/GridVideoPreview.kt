package com.dot.gallery.core.presentation.components

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.dot.gallery.core.LocalMediaViewerOverlayController
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.settings.GridVideoAutoplay
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.domain.settings.gridAutoplayIds
import com.dot.gallery.domain.util.isCloud
import com.dot.gallery.domain.util.isEncrypted
import com.dot.gallery.domain.util.isVideo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

class GridVideoSession(val config: GridVideoAutoplay, val active: State<Set<Long>>)
val LocalGridVideoSession = compositionLocalOf<GridVideoSession?> { null }

fun Media.gridPreviewEligible() = isVideo && !isCloud && !isEncrypted

@Composable
fun rememberGridVideoSession(
    state: LazyGridState,
    selection: State<Set<Long>>,
    canScroll: Boolean,
    mediaKey: Any,
    buildIndex: () -> Map<String, List<Long>>,
): GridVideoSession? {
    val config by rememberPreference(SettingsKeys.gridVideoAutoplay)
    val viewer = LocalMediaViewerOverlayController.current
    if (!config.enabled || viewer?.visible == true || !canScroll ||
        (!config.selected && !config.followScroll)) return null
    val index = remember(mediaKey) { buildIndex() }
    val active = remember(state, index, config) { mutableStateOf<Set<Long>>(emptySet()) }
    LaunchedEffect(state, index, config) {
        snapshotFlow {
            val layout = state.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
            val ids = layout.visibleItemsInfo.sortedBy {
                abs(it.offset.y + it.size.height / 2f - center)
            }.flatMap { item -> index[item.key as? String ?: ""] ?: emptyList() }
            // Do not constantly allocate new decoders during a fling. Selected videos
            // retain priority; center-only previews resume after the grid settles.
            val moving = state.isScrollInProgress
            gridAutoplayIds(if (moving) config.copy(followScroll = false) else config, ids, selection.value)
        }.collectLatest { ids ->
            if (ids.isNotEmpty() && config.followScroll) delay(100)
            active.value = ids
        }
    }
    return remember(config, active) { GridVideoSession(config, active) }
}

@Composable
expect fun GridVideoPreview(media: Media, config: GridVideoAutoplay, fit: Boolean, modifier: Modifier)
