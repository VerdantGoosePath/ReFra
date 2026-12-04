/*
 * SPDX-FileCopyrightText: 2023-2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core.presentation.components

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisallowComposableCalls
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.ui.util.fastFilter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dot.gallery.core.KeepAtTopOnPrepend
import com.dot.gallery.core.LocalMediaDistributor
import com.dot.gallery.core.LocalMediaSelector
import com.dot.gallery.core.presentation.components.Error
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.model.MediaItem
import com.dot.gallery.data.model.MediaMetadataState
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.domain.model.MosaicDisplayItem
import com.dot.gallery.domain.model.MosaicTilePattern
import com.dot.gallery.domain.model.mosaicPatternsForColumns
import com.dot.gallery.core.LocalMediaViewerOverlayController
import com.dot.gallery.core.LocalViewerDismissBridge
import com.dot.gallery.core.presentation.util.mosaicGridDragHandler
import com.dot.gallery.core.util.rememberFeedbackManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random
import com.dot.gallery.domain.model.BigTileSize
import com.dot.gallery.domain.model.isBigHeaderKey
import com.dot.gallery.core.ui.util.rememberedDerivedState
import com.dot.gallery.core.ui.util.supportsLoadingShimmer
import com.dot.gallery.core.presentation.util.mediaSharedElement
import org.jetbrains.compose.resources.stringResource
import com.dot.gallery.core.Constants.mosaicColumnsList
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.core.presentation.components.MediaItemHeader
import com.dot.gallery.core.image.thumbnail.rememberThumbnailMotionState
import com.dot.gallery.core.image.thumbnail.LocalThumbnailMotion
import com.dot.gallery.core.presentation.components.MediaImage
import com.dot.gallery.core.presentation.components.MediaCellState
import com.dot.gallery.core.presentation.components.LocalMediaCellState
import com.dot.gallery.core.ui.generated.resources.Res
import com.dot.gallery.core.ui.generated.resources.header_today
import com.dot.gallery.core.ui.generated.resources.header_yesterday


fun safeMosaicColumns(columns: Int): Int =
    columns.coerceIn(mosaicColumnsList.min(), mosaicColumnsList.max())

fun safeMosaicSpan(span: Int, columns: Int): Int =
    span.coerceIn(1, safeMosaicColumns(columns))

fun <T : Media> buildMosaicDisplayItems(
    mappedData: List<MediaItem<T>>,
    columns: Int = 4,
    actualAspectRatio: Boolean = false,
    aspectRatios: Map<Long, Float> = emptyMap(),
): List<MosaicDisplayItem<T>> {
    val safeColumns = safeMosaicColumns(columns)
    if (actualAspectRatio) {
        val result = ArrayList<MosaicDisplayItem<T>>()
        val section = ArrayList<MediaItem.MediaViewItem<T>>()
        fun flush() {
            if (section.isEmpty()) return
            val ratios = section.map { mosaicLayoutRatio(aspectRatios[it.media.id] ?: 1f) }
            var start = 0
            for (size in justifiedMosaicRowSizes(ratios, columns)) {
                val end = start + size
                result.add(MosaicDisplayItem.PairTileItem(
                    mediaItems = section.subList(start, end).toList(),
                    justifiedAspectRatios = ratios.subList(start, end).toList(),
                ))
                start = end
            }
            section.clear()
        }
        for (item in mappedData) {
            when (item) {
                is MediaItem.Header -> {
                    flush()
                    result.add(MosaicDisplayItem.HeaderItem(item))
                }
                is MediaItem.MediaViewItem -> section.add(item)
            }
        }
        flush()
        return result
    }
    val patterns = mosaicPatternsForColumns(safeColumns)
    val result = ArrayList<MosaicDisplayItem<T>>(mappedData.size + mappedData.size / 4)
    val buffer = ArrayList<MediaItem.MediaViewItem<T>>(16)
    var blockIndex = 0
    var groupRandom = Random(0)

    fun pickPattern(): MosaicTilePattern? {
        if (patterns.isEmpty()) return null
        val bufSize = buffer.size
        val eligible = patterns.filter { it.itemsConsumed <= bufSize }
        if (eligible.isEmpty()) return null
        return eligible[groupRandom.nextInt(eligible.size)]
    }

    fun emitBlock(force: Boolean = false) {
        if (buffer.isEmpty()) return

        val pattern = pickPattern()

        if (pattern == null) {
            if (force) {
                for (item in buffer) result.add(MosaicDisplayItem.SingleItem(item))
                buffer.clear()
            }
            return
        }

        val leftSide = blockIndex % 2 == 0
        val consumedCount: Int

        when (pattern.companionType) {
            MosaicTilePattern.CompanionType.QUAD -> {
                val big = MosaicDisplayItem.BigTileItem(
                    mediaItem = buffer[0],
                    tileSize = com.dot.gallery.domain.model.BigTileSize.TILE_2x2,
                    dynamicSpan = pattern.bigTileSpan,
                    dynamicAspectRatio = pattern.bigTileAspectRatio,
                )
                val quad = MosaicDisplayItem.QuadTileItem(
                    listOf(buffer[1], buffer[2], buffer[3], buffer[4])
                )
                if (leftSide) { result.add(big); result.add(quad) }
                else { result.add(quad); result.add(big) }
                consumedCount = 5
            }
            MosaicTilePattern.CompanionType.PAIR -> {
                val big = MosaicDisplayItem.BigTileItem(
                    mediaItem = buffer[0],
                    tileSize = com.dot.gallery.domain.model.BigTileSize.TILE_3x2,
                    dynamicSpan = pattern.bigTileSpan,
                    dynamicAspectRatio = pattern.bigTileAspectRatio,
                )
                val pair = MosaicDisplayItem.PairTileItem(
                    listOf(buffer[1], buffer[2])
                )
                if (leftSide) { result.add(big); result.add(pair) }
                else { result.add(pair); result.add(big) }
                consumedCount = 3
            }
            MosaicTilePattern.CompanionType.SINGLES -> {
                val big = MosaicDisplayItem.BigTileItem(
                    mediaItem = buffer[0],
                    tileSize = com.dot.gallery.domain.model.BigTileSize.TILE_2x1,
                    dynamicSpan = pattern.bigTileSpan,
                    dynamicAspectRatio = pattern.bigTileAspectRatio,
                )
                val singles = (1 until pattern.itemsConsumed).map {
                    MosaicDisplayItem.SingleItem(buffer[it])
                }
                if (leftSide) {
                    result.add(big)
                    result.addAll(singles)
                } else {
                    result.addAll(singles)
                    result.add(big)
                }
                consumedCount = pattern.itemsConsumed
            }
        }

        // Remove consumed items in-place (avoids intermediate list copies)
        buffer.subList(0, consumedCount).clear()

        // Emit complete rows of singles (multiples of columns)
        val completeRowItems = (buffer.size / safeColumns) * safeColumns
        for (i in 0 until completeRowItems) {
            result.add(MosaicDisplayItem.SingleItem(buffer[i]))
        }

        if (force) {
            // End of section: emit partial row too
            for (i in completeRowItems until buffer.size) {
                result.add(MosaicDisplayItem.SingleItem(buffer[i]))
            }
            buffer.clear()
        } else if (completeRowItems > 0) {
            buffer.subList(0, completeRowItems).clear()
        }

        blockIndex++
    }

    for (item in mappedData) {
        when (item) {
            is MediaItem.Header -> {
                emitBlock(force = true)
                blockIndex = 0
                groupRandom = Random(item.key.hashCode().toLong())
                result.add(MosaicDisplayItem.HeaderItem(item))
            }
            is MediaItem.MediaViewItem -> {
                buffer.add(item)
                if (buffer.size >= safeColumns * 2 + 1) emitBlock()
            }
        }
    }
    emitBlock(force = true)
    return result
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun <T : Media> MosaicMediaGrid(
    modifier: Modifier = Modifier,
    gridState: LazyGridState,
    columns: Int = 4,
    mediaState: State<MediaState<T>>,
    metadataState: State<MediaMetadataState>,
    mappedData: List<MediaItem<T>>,
    paddingValues: PaddingValues,
    allowSelection: Boolean,
    canScroll: Boolean,
    allowHeaders: Boolean,
    bigHeaders: Boolean = false,
    aboveGridContent: @Composable (() -> Unit)?,
    /**
     * Full-width content after the last media row, scrolling with the grid. Unlike
     * [aboveGridContent] it never shifts item indexes, so month scrubbing stays aligned.
     */
    belowGridContent: @Composable (() -> Unit)? = null,
    isScrolling: MutableState<Boolean>,
    emptyContent: @Composable () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    onRetry: (() -> Unit)? = null,
    showFavoriteIcon: Boolean = true,
    displayPlan: State<List<MosaicDisplayItem<T>>?>? = null,
    onMediaClick: @DisallowComposableCalls (media: T) -> Unit,
) {
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }.collectLatest {
            isScrolling.value = it
        }
    }

    val safeColumns = safeMosaicColumns(columns)
    val appearance by rememberPreference(SettingsKeys.thumbnailAppearance)
    val thumbnailGap = appearance.spacingDp(false).dp
    val mediaLabels by rememberPreference(SettingsKeys.showMediaLabels)
    val labelsOnThumbnail by rememberPreference(SettingsKeys.mediaLabelsOnThumbnail)
    val labelFontSize by rememberPreference(SettingsKeys.mediaLabelFontSize)
    val labelOverflow = rememberGalleryLabelOverflow()
    val reservedLabelHeight = if (mediaLabels && !labelsOnThumbnail) mediaLabelHeight(labelFontSize) else 0.dp
    val actualAspectRatio by rememberPreference(SettingsKeys.mosaicActualAspectRatio)
    val plan = displayPlan ?: rememberMosaicDisplayPlan(mappedData, allowHeaders, columns, metadataState)
    val displayItems = plan.value
    KeepAtTopOnPrepend(gridState, displayItems?.firstOrNull()?.key)

    val contentState = mediaContentState(
        isLoading = mediaState.value.isLoading,
        error = mediaState.value.error,
        isEmpty = mediaState.value.media.isEmpty(),
    )
    if (contentState != MediaContentState.CONTENT) {
        Column(
            modifier = modifier.padding(paddingValues).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (contentState) {
                MediaContentState.ERROR -> Error(
                    errorMessage = mediaState.value.error,
                    onRetry = onRetry,
                )
                MediaContentState.LOADING -> LoadingMediaContent(grid = safeColumns, canShimmer = supportsLoadingShimmer)
                MediaContentState.EMPTY -> emptyContent()
                MediaContentState.CONTENT -> Unit
            }
        }
        return
    }

    if (displayItems == null) {
        Column(modifier = modifier.padding(paddingValues).fillMaxSize()) {
            LoadingMediaContent(grid = safeColumns, canShimmer = false)
        }
        return
    }
    val feedbackManager = rememberFeedbackManager()
    val scrolling by rememberedDerivedState { gridState.isScrollInProgress }
    var canAnimate by rememberSaveable { mutableStateOf(!scrolling) }
    LaunchedEffect(scrolling) {
        if (!canAnimate) delay(500)
        canAnimate = !scrolling
    }
    // pinch-zoom changes the mosaic column (slot) count at runtime. The
    // persisted LazyGridState's item-placement animator keeps per-lane arrays
    // sized for the previous column count, so animating an item across the
    // slot-count change indexes a stale lane and throws an
    // ArrayIndexOutOfBoundsException in the draw pass. canScroll is false exactly
    // while zooming, so suppress item animations then and let the animator
    // rebuild cleanly once the new column count is stable.
    val animateItems = canScroll && !actualAspectRatio
    val selector = LocalMediaSelector.current
    val isSelectionActive by selector.isSelectionActive.collectAsStateWithLifecycle()
    val selectedMedia = selector.selectedMedia.collectAsStateWithLifecycle()

    // Prune stale selection IDs when media list changes (e.g. external file deletion)
    val mediaIds = remember(mediaState.value.media) {
        mediaState.value.media.mapTo(HashSet()) { it.id }
    }
    LaunchedEffect(mediaIds) {
        val currentSelection = selector.selectedMedia.value
        if (currentSelection.isNotEmpty()) {
            val pruned = currentSelection.intersect(mediaIds)
            if (pruned.size != currentSelection.size) {
                selector.rawUpdateSelection(pruned)
            }
        }
    }

    val autoScrollSpeed = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(autoScrollSpeed.floatValue) {
        if (autoScrollSpeed.floatValue != 0f) {
            while (isActive) {
                gridState.scrollBy(autoScrollSpeed.floatValue)
                delay(10)
            }
        }
    }
    val scrollGestureActive = remember { mutableStateOf(false) }

    val orderedGridKeys = remember(displayItems) {
        displayItems.mapNotNull { item ->
            when (item) {
                is MosaicDisplayItem.HeaderItem -> null
                else -> item.key
            }
        }
    }
    val gridKeyToMediaIds = remember(displayItems) {
        buildMap<String, List<Long>> {
            for (item in displayItems) {
                when (item) {
                    is MosaicDisplayItem.HeaderItem -> {}
                    is MosaicDisplayItem.BigTileItem -> put(item.key, listOf(item.mediaItem.media.id))
                    is MosaicDisplayItem.QuadTileItem -> put(item.key, item.mediaItems.map { it.media.id })
                    is MosaicDisplayItem.PairTileItem -> put(item.key, item.mediaItems.map { it.media.id })
                    is MosaicDisplayItem.SingleItem -> put(item.key, listOf(item.mediaItem.media.id))
                }
            }
        }
    }
    val justifiedRowRatios = remember(displayItems) {
        displayItems.mapNotNull { item ->
            (item as? MosaicDisplayItem.PairTileItem<T>)?.takeIf { it.justifiedAspectRatios.isNotEmpty() }
                ?.let { it.key to it.justifiedAspectRatios }
        }.toMap()
    }
    val mediaViewerOverlay = LocalMediaViewerOverlayController.current
    val dismissBridge = LocalViewerDismissBridge.current
    val returnMediaId = mediaViewerOverlay?.currentMediaId ?: -1L
    LaunchedEffect(
        mediaViewerOverlay?.visible,
        dismissBridge != null,
        returnMediaId,
        displayItems,
        gridKeyToMediaIds,
        mediaState.value.mediaGroups,
    ) {
        // Prepositioning exists only so a committed dismiss flight finds its target
        // cell composed — skip it entirely where no overlay host can run the flight.
        if (mediaViewerOverlay?.visible == true && dismissBridge != null && returnMediaId != -1L) {
            val localIndex = displayItems.indexOfFirst { item ->
                val mediaIds = gridKeyToMediaIds[item.key].orEmpty()
                mediaIds.any { id ->
                    id == returnMediaId ||
                        mediaState.value.mediaGroups[id]?.any { it.id == returnMediaId } == true
                }
            }
            val targetIndex = (if (aboveGridContent != null) 1 else 0) + localIndex
            if (localIndex >= 0 && gridState.layoutInfo.visibleItemsInfo.none {
                    it.index == targetIndex
                }
            ) {
                gridState.scrollMinimallyToItem(targetIndex)
            }
        }
    }

    val groupAwareUpdateSelection: (Set<Long>) -> Unit = remember(mediaState) {
        { ids ->
            val groups = mediaState.value.mediaGroups
            if (groups.isEmpty()) {
                selector.rawUpdateSelection(ids)
            } else {
                val expanded = mutableSetOf<Long>()
                for (id in ids) {
                    val group = groups[id]
                    if (group != null) {
                        group.forEach { expanded.add(it.id) }
                    } else {
                        expanded.add(id)
                    }
                }
                selector.rawUpdateSelection(expanded)
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    BackHandler(
        enabled = isSelectionActive && allowSelection
    ) {
        feedbackManager.vibrate()
        selector.clearSelection()
    }

    Box {
        val favoriteIconPosition by rememberPreference(SettingsKeys.favoriteIconPosition)
        val resolutionBadges by rememberPreference(SettingsKeys.resolutionBadges)
        val resolutionBadgeMinMp by rememberPreference(SettingsKeys.resolutionBadgeMinMp)
        val cloudSyncStates by LocalMediaDistributor.current.cloudSyncStates.collectAsStateWithLifecycle()
        val cellState = remember(isSelectionActive, selectedMedia.value, favoriteIconPosition, resolutionBadges, resolutionBadgeMinMp, cloudSyncStates, showFavoriteIcon, appearance, mediaLabels, labelsOnThumbnail, labelFontSize, labelOverflow) {
            MediaCellState(isSelectionActive, selectedMedia.value, favoriteIconPosition, cloudSyncStates, resolutionBadges = resolutionBadges, resolutionBadgeMinMp = resolutionBadgeMinMp, showFavoriteIcon = showFavoriteIcon, thumbnailCornerDp = appearance.cornerDp(false), showMediaLabels = mediaLabels, labelsOnThumbnail = labelsOnThumbnail, mediaLabelFontSize = labelFontSize, labelOverflow = labelOverflow)
        }
        // publish debounced scroll-motion for the mosaic grid too.
        val thumbnailMotion = rememberThumbnailMotionState({ gridState.isScrollInProgress })
        val autoplay = rememberGridVideoSession(gridState, selectedMedia, canScroll, displayItems) {
            displayItems.associate { item ->
                val members = when (item) {
                    is MosaicDisplayItem.HeaderItem -> emptyList()
                    is MosaicDisplayItem.BigTileItem -> listOf(item.mediaItem)
                    is MosaicDisplayItem.SingleItem -> listOf(item.mediaItem)
                    is MosaicDisplayItem.PairTileItem -> item.mediaItems
                    is MosaicDisplayItem.QuadTileItem -> item.mediaItems
                }
                item.key to members.filter { it.media.gridPreviewEligible() }.map { it.media.id }
            }
        }
        key(safeColumns) {
        CompositionLocalProvider(
            LocalGridVideoSession provides autoplay,
            LocalMediaCellState provides cellState,
            LocalThumbnailMotion provides thumbnailMotion,
        ) {
        LazyVerticalGrid(
            state = gridState,
            modifier = modifier
                .fillMaxSize()
                .testTag("media_grid_mosaic")
                .mosaicGridDragHandler(
                    lazyGridState = gridState,
                    haptics = LocalHapticFeedback.current,
                    selectedIds = selectedMedia,
                    updateSelectedIds = groupAwareUpdateSelection,
                    autoScrollSpeed = autoScrollSpeed,
                    autoScrollThreshold = with(LocalDensity.current) { 40.dp.toPx() },
                    scrollGestureActive = scrollGestureActive,
                    layoutDirection = LocalLayoutDirection.current,
                    contentPadding = paddingValues,
                    orderedGridKeys = orderedGridKeys,
                    gridKeyToMediaIds = gridKeyToMediaIds,
                    justifiedRowRatios = justifiedRowRatios,
                    justifiedColumns = columns,
                     justifiedSpacing = thumbnailGap,
                ),
            columns = GridCells.Fixed(safeColumns),
            contentPadding = paddingValues,
            userScrollEnabled = canScroll,
            horizontalArrangement = Arrangement.spacedBy(thumbnailGap),
            verticalArrangement = Arrangement.spacedBy(thumbnailGap)
        ) {
            if (aboveGridContent != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "aboveGrid") {
                    aboveGridContent()
                }
            }

            items(
                count = displayItems.size,
                key = { displayItems[it].key },
                contentType = { idx ->
                    when (val item = displayItems[idx]) {
                        is MosaicDisplayItem.HeaderItem -> "header"
                        is MosaicDisplayItem.BigTileItem -> "big"
                        is MosaicDisplayItem.QuadTileItem -> "quad"
                        is MosaicDisplayItem.PairTileItem -> if (item.justifiedAspectRatios.isNotEmpty()) "justified_row" else "pair"
                        is MosaicDisplayItem.SingleItem -> "single"
                    }
                },
                span = { idx ->
                    when (val item = displayItems[idx]) {
                        is MosaicDisplayItem.HeaderItem -> GridItemSpan(maxLineSpan)
                        is MosaicDisplayItem.BigTileItem -> GridItemSpan(
                            safeMosaicSpan(item.dynamicSpan, safeColumns)
                        )
                        is MosaicDisplayItem.QuadTileItem -> GridItemSpan(
                            safeMosaicSpan(2, safeColumns)
                        )
                        is MosaicDisplayItem.PairTileItem -> GridItemSpan(if (item.justifiedAspectRatios.isNotEmpty()) maxLineSpan else 1)
                        is MosaicDisplayItem.SingleItem -> GridItemSpan(1)
                    }
                }
            ) { idx ->
                when (val item = displayItems[idx]) {
                    is MosaicDisplayItem.HeaderItem -> {
                        TimelineHeaderItem(
                            header = item.header,
                            mediaState = mediaState,
                            selectedMedia = selectedMedia,
                            isSelectionActive = isSelectionActive,
                            allowSelection = allowSelection,
                            bigHeaders = bigHeaders,
                            onMediaClick = { media -> onMediaClick(media) },
                            modifier = if (animateItems) Modifier.animateItem(fadeInSpec = null) else Modifier,
                        )
                    }
                    is MosaicDisplayItem.BigTileItem -> {
                        val mi = item.mediaItem
                        with(sharedTransitionScope) {
                            MediaImage(
                                modifier = Modifier
                                    .mediaSharedElement(
                                        allowAnimation = canAnimate,
                                        media = mi.media,
                                        animatedVisibilityScope = animatedContentScope
                                    )
                                    .then(if (animateItems) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = if (scrolling) null else spring()) else Modifier)
                                    .fixedMosaicBlockHeight(item.dynamicSpan, if (item.tileSize == BigTileSize.TILE_2x1) 1 else 2, thumbnailGap, reservedLabelHeight),
                                media = mi.media,
                                stackCount = mi.stackCount,
                                isCloudGroup = mi.isCloudGroup,
                                aspectRatio = item.dynamicAspectRatio,
                                canClick = { canScroll },
                                onMediaClick = { onMediaClick(it) },
                                metadataState = metadataState,
                                onItemSelect = {
                                    if (allowSelection) {
                                        feedbackManager.vibrate()
                                        selector.toggleSelectionById(
                                            mediaState = mediaState.value,
                                            mediaId = it.id
                                        )
                                    }
                                }
                            )
                        }
                    }
                    is MosaicDisplayItem.QuadTileItem -> {
                        val items = item.mediaItems
                        Box(modifier = Modifier.fixedMosaicBlockHeight(2, 2, thumbnailGap, reservedLabelHeight)) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(modifier = Modifier.weight(1f)) {
                                    for (i in 0..1) {
                                        if (i > 0) Spacer(Modifier.width(thumbnailGap))
                                        val mi = items.getOrNull(i)
                                        if (mi != null) {
                                            with(sharedTransitionScope) {
                                                MediaImage(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .mediaSharedElement(
                                                            allowAnimation = canAnimate,
                                                            media = mi.media,
                                                            animatedVisibilityScope = animatedContentScope
                                                        ),
                                                    media = mi.media,
                                                    stackCount = mi.stackCount,
                                                    isCloudGroup = mi.isCloudGroup,
                                                    canClick = { canScroll },
                                                    onMediaClick = { onMediaClick(it) },
                                                    metadataState = metadataState,
                                                    onItemSelect = {
                                                        if (allowSelection) {
                                                            feedbackManager.vibrate()
                                                            selector.toggleSelectionById(
                                                                mediaState = mediaState.value,
                                                                mediaId = it.id
                                                            )
                                                        }
                                                    }
                                                )
                                            }
                                        } else Spacer(Modifier.weight(1f))
                                    }
                                }
                                Spacer(Modifier.height(thumbnailGap))
                                Row(modifier = Modifier.weight(1f)) {
                                    for (i in 2..3) {
                                        if (i > 2) Spacer(Modifier.width(thumbnailGap))
                                        val mi = items.getOrNull(i)
                                        if (mi != null) {
                                            with(sharedTransitionScope) {
                                                MediaImage(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .mediaSharedElement(
                                                            allowAnimation = canAnimate,
                                                            media = mi.media,
                                                            animatedVisibilityScope = animatedContentScope
                                                        ),
                                                    media = mi.media,
                                                    stackCount = mi.stackCount,
                                                    isCloudGroup = mi.isCloudGroup,
                                                    canClick = { canScroll },
                                                    onMediaClick = { onMediaClick(it) },
                                                    metadataState = metadataState,
                                                    onItemSelect = {
                                                        if (allowSelection) {
                                                            feedbackManager.vibrate()
                                                            selector.toggleSelectionById(
                                                                mediaState = mediaState.value,
                                                                mediaId = it.id
                                                            )
                                                        }
                                                    }
                                                )
                                            }
                                        } else Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    is MosaicDisplayItem.PairTileItem -> {
                        val pairItems = item.mediaItems
                        val ratios = item.justifiedAspectRatios
                        if (ratios.isNotEmpty()) {
                            // Measure the whole row once with pixel-exact dimensions, without
                            // per-cell subcomposition or changing constraints when thumbnails load.
                            Layout(
                                modifier = Modifier.fillMaxWidth(),
                                content = {
                                    pairItems.forEachIndexed { i, mi ->
                                        key(mi.key) {
                                            with(sharedTransitionScope) {
                                                MediaImage(
                                                    modifier = Modifier.mediaSharedElement(
                                                        allowAnimation = canAnimate,
                                                        media = mi.media,
                                                        animatedVisibilityScope = animatedContentScope,
                                                    ),
                                                    media = mi.media,
                                                    stackCount = mi.stackCount,
                                                    isCloudGroup = mi.isCloudGroup,
                                                    aspectRatio = ratios[i],
                                                    fitThumbnail = true,
                                                    canClick = { canScroll },
                                                    onMediaClick = { onMediaClick(it) },
                                                    metadataState = metadataState,
                                                    onItemSelect = {
                                                        if (allowSelection) {
                                                            feedbackManager.vibrate()
                                                            selector.toggleSelectionById(mediaState = mediaState.value, mediaId = it.id)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            ) { measurables, constraints ->
                                val geometry = justifiedMosaicGeometry(constraints.maxWidth, thumbnailGap.roundToPx(), ratios, columns)
                                val labelHeight = if (mediaLabels && !labelsOnThumbnail) mediaLabelHeight(labelFontSize).roundToPx() else 0
                                val height = (geometry.height + labelHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
                                val children = measurables.mapIndexed { i, measurable ->
                                    measurable.measure(Constraints.fixed(geometry.widths.getOrElse(i) { 0 }, height))
                                }
                                layout(constraints.maxWidth, height) {
                                    var x = geometry.start
                                    children.forEach { child ->
                                        child.placeRelative(x, 0)
                                        x += child.width + geometry.gap
                                    }
                                }
                            }
                        } else Box(modifier = Modifier.fixedMosaicBlockHeight(1, 2, thumbnailGap, reservedLabelHeight)) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                for (i in 0..1) {
                                    if (i > 0) Spacer(Modifier.height(thumbnailGap))
                                    val mi = pairItems.getOrNull(i)
                                    if (mi != null) {
                                        with(sharedTransitionScope) {
                                            MediaImage(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .mediaSharedElement(
                                                        allowAnimation = canAnimate,
                                                        media = mi.media,
                                                        animatedVisibilityScope = animatedContentScope
                                                    ),
                                                media = mi.media,
                                                stackCount = mi.stackCount,
                                                isCloudGroup = mi.isCloudGroup,
                                                canClick = { canScroll },
                                                onMediaClick = { onMediaClick(it) },
                                                metadataState = metadataState,
                                                onItemSelect = {
                                                    if (allowSelection) {
                                                        feedbackManager.vibrate()
                                                        selector.toggleSelectionById(
                                                            mediaState = mediaState.value,
                                                            mediaId = it.id
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    } else Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    is MosaicDisplayItem.SingleItem -> {
                        val mi = item.mediaItem
                        with(sharedTransitionScope) {
                            MediaImage(
                                modifier = Modifier
                                    .mediaSharedElement(
                                        allowAnimation = canAnimate,
                                        media = mi.media,
                                        animatedVisibilityScope = animatedContentScope
                                    )
                                    .then(if (animateItems) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = if (scrolling) null else spring()) else Modifier),
                                media = mi.media,
                                stackCount = mi.stackCount,
                                isCloudGroup = mi.isCloudGroup,
                                aspectRatio = 1f,
                                canClick = { canScroll },
                                onMediaClick = { onMediaClick(it) },
                                metadataState = metadataState,
                                onItemSelect = {
                                    if (allowSelection) {
                                        feedbackManager.vibrate()
                                        selector.toggleSelectionById(
                                            mediaState = mediaState.value,
                                            mediaId = it.id
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (belowGridContent != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "belowGrid") {
                    belowGridContent()
                }
            }
        }
        }
        }
    }
}

/** The fixed mosaic's companions and large tile share the same grid-unit height.
 * Each small image row reserves its own label space, including when the neighbour is a large tile.
 */
private fun Modifier.fixedMosaicBlockHeight(span: Int, rows: Int, gap: Dp, label: Dp): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val child = measurable.measure(constraints)
        layout(child.width, child.height) { child.placeRelative(0, 0) }
    } else {
        val gapPx = gap.roundToPx()
        val unit = (constraints.maxWidth - (span - 1) * gapPx).coerceAtLeast(0).toFloat() / span.coerceAtLeast(1)
        val height = (unit * rows + (rows - 1) * gapPx + rows * label.roundToPx()).roundToInt()
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        val child = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(child.width, child.height) { child.placeRelative(0, 0) }
    }
}
