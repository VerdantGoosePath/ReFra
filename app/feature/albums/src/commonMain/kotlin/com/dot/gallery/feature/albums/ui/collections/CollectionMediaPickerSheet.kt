package com.dot.gallery.feature.albums.ui.collections

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.AlbumMediaLoadMode
import com.dot.gallery.core.LocalMediaDistributor
import com.dot.gallery.core.presentation.components.DragHandle
import com.dot.gallery.core.presentation.components.ExpressiveSheetShape
import com.dot.gallery.core.presentation.components.LocalMediaImageRenderer
import com.dot.gallery.core.ui.util.AppBottomSheetState
import com.dot.gallery.domain.model.Album
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.domain.util.getUri
import com.dot.gallery.domain.util.isCloud
import com.dot.gallery.domain.util.isEncrypted
import kotlinx.coroutines.launch

/** Selection is kept by real bucket ID, never by synthetic merged-album ID. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun CollectionMediaPickerSheet(
    state: AppBottomSheetState,
    mode: String,
    initialName: String = "",
    collectionId: Long? = null,
    initialCover: Long? = null,
    children: (Album, List<Album>) -> List<Album> = { _, _ -> emptyList() },
    onSave: (String, List<Long>, List<Long>, Long?) -> Unit,
) {
    if (!state.isVisible) return
    val distributor = LocalMediaDistributor.current
    val albumsState by distributor.albumsFlow.collectAsState()
    val locked by distributor.lockedAlbumsFlow.collectAsState()
    val lockedIds = remember(locked) { locked.map { it.id }.toSet() }
    val raw = remember(albumsState, lockedIds) {
        albumsState.albumsWithBlacklisted.filter { !it.isLocked && it.id !in lockedIds && isSelectableCollectionAlbumId(it.id) }
    }
    val allowedIds = remember(albumsState, lockedIds) {
        albumsState.albums.flatMap { it.sourceAlbumIds }.filter { isSelectableCollectionAlbumId(it) && it !in lockedIds }.toSet()
    }
    fun sources(album: Album): List<Long> = album.sourceAlbumIds.filter { it in allowedIds }
    val roots = remember(albumsState, lockedIds) {
        albumsState.albums.filter { !it.isLocked && it.sourceAlbumIds.any { id -> id in allowedIds } }
    }
    val folderIds = remember { mutableStateListOf<Long>() }
    val mediaIds = remember { mutableStateListOf<Long>() }
    val known = remember { mutableStateMapOf<Long, UriMedia>() }
    val stack = remember { mutableStateListOf<Album>() }
    // Only automatically selected folders are replaced by a more specific choice;
    // explicit selections in earlier levels remain intact.
    val autoAdded = remember { mutableStateMapOf<Long, List<Long>>() }
    var pathTab by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var name by remember(initialName) { mutableStateOf(initialName) }
    var cover by remember(initialCover) { mutableStateOf(initialCover) }
    var step by remember { mutableIntStateOf(if (mode == "rename" || mode == "cover") 2 else 1) }
    val scope = rememberCoroutineScope()
    val current = stack.lastOrNull()
    val subfolders = remember(current, raw, allowedIds) {
        current?.let { children(it, raw.filter { album -> album.id in allowedIds }) }
            ?.filter { !it.isLocked && it.sourceAlbumIds.any { id -> id in allowedIds } }.orEmpty()
    }
    val flow = remember(current?.id, distributor) { current?.let { distributor.albumTimelineMediaFlow(it.id, AlbumMediaLoadMode.Complete) } }
    val mediaState = if (flow != null) flow.collectAsState(initial = MediaState<UriMedia>()).value else MediaState<UriMedia>(isLoading = false)
    val media = remember(mediaState, subfolders, allowedIds) {
        val childIds = subfolders.flatMap { it.sourceAlbumIds }.toSet()
        (mediaState.pagerMedia.ifEmpty { mediaState.media }).filter { !it.isCloud && !it.isEncrypted && it.albumID in allowedIds && it.albumID !in childIds }.distinctBy { it.id }
    }
    val timeline = if (pathTab || step == 2 && mode == "create")
        distributor.timelineMediaFlow.collectAsState(initial = MediaState<UriMedia>()).value else MediaState<UriMedia>()
    val collectionFlow = remember(collectionId) { collectionId?.let { distributor.collectionMediaFlow(it) } }
    val existing = if (step == 2 && collectionFlow != null) collectionFlow.collectAsState().value else MediaState<UriMedia>()
    val chosenFolderCovers = remember { mutableStateMapOf<Long, List<UriMedia>>() }
    val chosenFolders = folderIds.toList()
    LaunchedEffect(step, chosenFolders) {
        if (step == 2 && mode == "create") {
            for (id in chosenFolders) {
                if (id in chosenFolderCovers) continue
                val result = distributor.albumTimelineMediaFlow(id, AlbumMediaLoadMode.Complete)
                    .first { !it.isLoading && !it.isPartial }
                chosenFolderCovers[id] = result.pagerMedia.ifEmpty { result.media }.filter { it.albumID == id }
            }
        }
    }
    fun clearAuto() {
        current?.let { autoAdded.remove(it.id)?.forEach { id -> folderIds.remove(id) } }
    }
    fun toggleAlbum(album: Album) {
        clearAuto()
        val ids = sources(album)
        if (ids.all { it in folderIds }) folderIds.removeAll(ids.toSet())
        else ids.forEach { if (it !in folderIds) folderIds.add(it) }
    }
    fun openAlbum(album: Album) {
        clearAuto()
        val new = sources(album).filterNot { it in folderIds }
        folderIds.addAll(new)
        autoAdded[album.id] = new
        stack.add(album)
    }
    fun toggleMedia(item: UriMedia) {
        clearAuto()
        known[item.id] = item
        if (!mediaIds.remove(item.id)) mediaIds.add(item.id)
    }
    val selectionCount = folderIds.size + mediaIds.size
    val regex = remember(query) { query.takeIf { it.isNotBlank() }?.let { runCatching { Regex(it, RegexOption.IGNORE_CASE) }.getOrNull() } }
    val pathMatches = remember(regex, raw, allowedIds) { if (regex == null) emptyList() else raw.filter { it.id in allowedIds && regex.containsMatchIn(it.absolutePath) } }
    val pathMedia = remember(regex, timeline, allowedIds) {
        if (regex == null) emptyList() else timeline.pagerMedia.ifEmpty { timeline.media }.filter {
            it.albumID in allowedIds && !it.isCloud && !it.isEncrypted && regex.containsMatchIn(it.path)
        }.distinctBy { it.id }
    }
    val displayedAlbums = if (pathTab) pathMatches else if (current == null) roots else subfolders
    val displayedMedia = if (pathTab) pathMedia else media
    val covers = if (mode == "create") {
        (known.values.toList() + chosenFolderCovers.values.flatten() + timeline.pagerMedia.ifEmpty { timeline.media }).filter {
            (it.id in mediaIds || it.albumID in folderIds) && it.albumID in allowedIds && !it.isCloud && !it.isEncrypted
        }.distinctBy { it.id }
    } else existing.pagerMedia.ifEmpty { existing.media }.filter { !it.isCloud && !it.isEncrypted }
    // Recheck membership when saving, including locks or ignored rules changed while the sheet was open.
    fun save(coverOverride: Long? = cover) {
        val validAlbums = folderIds.filter { it in allowedIds }
        val validMedia = mediaIds.filter { id -> known[id]?.albumID in allowedIds }
        val selectedCover = coverOverride?.takeIf { id -> covers.any { it.id == id } || id == initialCover }
        scope.launch {
            state.hide()
            onSave(name.trim(), validAlbums, validMedia, selectedCover)
        }
    }
    ModalBottomSheet(
        sheetState = state.sheetState, onDismissRequest = { scope.launch { state.hide() } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow, shape = ExpressiveSheetShape,
        dragHandle = { DragHandle(modifier = Modifier.padding(vertical = 5.dp)) },
    ) {
        BackHandler(enabled = step == 2 && mode == "create" || step == 1 && current != null && !pathTab) {
            if (step == 2) step = 1 else if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        }
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(horizontal = 16.dp).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (step == 1 && current != null && !pathTab || step == 2 && mode == "create") {
                    IconButton(onClick = { if (step == 2) step = 1 else stack.removeAt(stack.lastIndex) }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                }
                Text(when {
                    step == 1 -> if (mode == "create") "1. Choose media" else "Add media"
                    mode == "create" -> "2. Name and cover"
                    mode == "cover" -> "Change cover"
                    else -> "Edit collection"
                }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            }
            AnimatedContent(targetState = step, modifier = Modifier.weight(1f), label = "collection step") { page ->
                if (page == 1) Column(Modifier.fillMaxSize()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !pathTab, onClick = { pathTab = false }, label = { Text("Media") })
                        FilterChip(selected = pathTab, onClick = { pathTab = true }, label = { Text("Path") })
                    }
                    if (pathTab) OutlinedTextField(query, { query = it }, label = { Text("Path or regular expression") },
                        singleLine = true, isError = query.isNotBlank() && regex == null, modifier = Modifier.fillMaxWidth())
                    else current?.let { Text(it.relativePath.ifBlank { it.label }, style = MaterialTheme.typography.bodyMedium) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("$selectionCount selected", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { folderIds.clear(); mediaIds.clear(); autoAdded.clear() }) { Text("Clear") }
                        TextButton(onClick = {
                            clearAuto()
                            displayedAlbums.flatMap(::sources).distinct().forEach { if (it !in folderIds) folderIds.add(it) }
                            displayedMedia.forEach { item -> known[item.id] = item; if (item.id !in mediaIds && item.albumID !in folderIds) mediaIds.add(item.id) }
                        }) { Text("Select all") }
                    }
                    if (mediaState.isLoading && current != null || pathTab && timeline.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    LazyVerticalGrid(columns = GridCells.Adaptive(94.dp), modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(displayedAlbums, key = { "album_${it.id}" }) { album ->
                            val checked = sources(album).all { it in folderIds }
                            PickerTile(album.uri, album.label, checked,
                                onClick = { if (selectionCount == 0 && !pathTab) openAlbum(album) else toggleAlbum(album) },
                                onLongClick = { if (selectionCount == 0 || pathTab) toggleAlbum(album) else openAlbum(album) })
                        }
                        items(displayedMedia, key = { "media_${it.id}" }) { item ->
                            PickerTile(item.getUri(), item.label, item.id in mediaIds || item.albumID in folderIds, onClick = { toggleMedia(item) })
                        }
                    }
                    Text("Tap an album to open it. When selecting, tap to select or hold to open.", style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 8.dp))
                } else Column(Modifier.fillMaxSize()) {
                    if (mode != "cover") OutlinedTextField(name, { name = it }, label = { Text("Collection name") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Cover", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        FilterChip(selected = cover == null, onClick = { cover = null; if (mode == "cover") save(null) }, label = { Text("Automatic") })
                    }
                    if (existing.isLoading && collectionId != null || mode == "create" && timeline.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    LazyVerticalGrid(columns = GridCells.Adaptive(92.dp), modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(covers, key = { it.id }) { item ->
                            PickerTile(item.getUri(), item.label, cover == item.id, onClick = { cover = item.id; if (mode == "cover") save(item.id) })
                        }
                    }
                }
            }
            if (mode != "cover") Button(
                enabled = if (step == 1) mode == "create" || selectionCount > 0 else mode == "cover" || name.isNotBlank(),
                onClick = { if (step == 1 && mode == "create") step = 2 else save() },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            ) { Text(if (step == 1 && mode == "create") "Continue" else if (mode == "add") "Add selected" else "Save") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickerTile(model: Any?, label: String, checked: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            LocalMediaImageRenderer.current.RenderImage(Modifier.fillMaxSize(), model, ContentScale.Crop, label, signature = model)
            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(50)))
        }
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(3.dp))
    }
}
