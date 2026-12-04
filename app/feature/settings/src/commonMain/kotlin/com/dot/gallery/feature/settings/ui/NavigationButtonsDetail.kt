package com.dot.gallery.feature.settings.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.presentation.components.GalleryPageTopBar
import com.dot.gallery.core.presentation.components.LocalMediaImageRenderer
import com.dot.gallery.core.presentation.components.navigationIcon
import com.dot.gallery.core.presentation.components.navigationShortcutIcons
import com.dot.gallery.core.presentation.components.rememberScrolledUnderTopBar
import com.dot.gallery.core.presentation.util.LocalHazeState
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.model.Album
import com.dot.gallery.domain.settings.*
import dev.chrisbanes.haze.hazeSource

private fun NavigationButtonSpec.displayName(): String = when (kind) {
    NavigationButtonKind.TIMELINE -> "Timeline"
    NavigationButtonKind.LIBRARY -> "Library"
    NavigationButtonKind.FAVORITES -> "Favourites"
    NavigationButtonKind.SETTINGS -> "Settings"
    NavigationButtonKind.ALBUM -> label
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun NavigationButtonsDetail(
    albums: List<Album>,
    children: (Album) -> List<Album>,
    onBack: () -> Unit,
) {
    var stored by rememberPreference(SettingsKeys.navigationButtons)
    val buttons = stored.validNavigationButtons()
    // Keep drag order local until release so rapid swaps cannot race the settings store.
    var draft by remember { mutableStateOf<List<NavigationButtonSpec>?>(null) }
    val shown = draft ?: buttons
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    var add by remember { mutableStateOf(false) }
    var shortcut by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    fun move(key: String, delta: Int, commit: Boolean) {
        val current = draft ?: buttons
        val from = current.indexOfFirst { it.key == key }
        val to = from + delta
        if (from < 0 || to !in current.indices) return
        val next = current.toMutableList().apply { add(to, removeAt(from)) }
        if (commit) stored = next else draft = next
    }

    Scaffold(topBar = {
        GalleryPageTopBar("Navigation buttons", onBack = onBack, hazeState = LocalHazeState.current,
            scrolled = rememberScrolledUnderTopBar(listState))
    }) { padding ->
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().hazeSource(LocalHazeState.current),
            userScrollEnabled = dragged == null, contentPadding = padding,
            horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                Text("Choose which destinations appear in both navigation styles. Hold and drag, or use the arrows to reorder. Search stays accessible beside the destinations.",
                    modifier = Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium)
            }
            itemsIndexed(shown, key = { _, button -> button.key }) { index, button ->
                ActionEditorListItem(
                    entry = ActionEditorEntry(button.navigationIcon(), button.displayName(),
                        if (button.kind == NavigationButtonKind.ALBUM) "Album shortcut" else "Destination"),
                    position = actionEditorPosition(index, shown.size),
                    isLocked = false, canRemove = shown.size > 1,
                    isDragging = dragged == button.key, dragOffset = if (dragged == button.key) dragOffset else 0f,
                    onDragStart = { draft = buttons; dragged = button.key; dragOffset = 0f },
                    onDrag = { dy ->
                        if (dragged == button.key) {
                            dragOffset += dy
                            val current = draft ?: buttons
                            val at = current.indexOfFirst { it.key == button.key }
                            if (dragOffset > threshold / 2 && at < current.lastIndex) {
                                move(button.key, 1, false); dragOffset -= threshold
                            } else if (dragOffset < -threshold / 2 && at > 0) {
                                move(button.key, -1, false); dragOffset += threshold
                            }
                        }
                    },
                    onDragEnd = { draft?.let { stored = it }; draft = null; dragged = null; dragOffset = 0f },
                    onMoveUp = if (index > 0) ({ move(button.key, -1, true) }) else null,
                    onMoveDown = if (index < shown.lastIndex) ({ move(button.key, 1, true) }) else null,
                    onRemove = { if (buttons.size > 1) stored = buttons.filterNot { it.key == button.key } },
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                )
            }
            if (shown.size < MAX_NAVIGATION_BUTTONS) item {
                ActionEditorAddButton(onClick = { add = true }, modifier = Modifier.padding(16.dp).fillMaxWidth())
            }
        }
    }
    if (add) ModalBottomSheet(onDismissRequest = { add = false }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add navigation button", style = MaterialTheme.typography.titleLarge)
            NavigationButtonKind.entries.filter { it != NavigationButtonKind.ALBUM && buttons.none { b -> b.kind == it } }.forEach { kind ->
                val candidate = NavigationButtonSpec(kind)
                FilledTonalButton(onClick = { stored = (buttons + candidate).validNavigationButtons(); add = false }, modifier = Modifier.fillMaxWidth()) {
                    Icon(candidate.navigationIcon(), null); Spacer(Modifier.width(12.dp)); Text(candidate.displayName())
                }
            }
            FilledTonalButton(onClick = { add = false; shortcut = true }, enabled = albums.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Folder, null); Spacer(Modifier.width(12.dp)); Text("Album shortcut")
            }
        }
    }
    if (shortcut) AlbumShortcutSheet(albums, children, existing = buttons.mapNotNull { it.albumId }.toSet(),
        onDismiss = { shortcut = false }, onSave = { spec ->
            stored = (buttons + spec).validNavigationButtons()
            shortcut = false
        })
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun AlbumShortcutSheet(
    albums: List<Album>,
    children: (Album) -> List<Album>,
    existing: Set<Long>,
    onDismiss: () -> Unit,
    onSave: (NavigationButtonSpec) -> Unit,
) {
    var stack by remember { mutableStateOf(emptyList<Album>()) }
    var selected by remember { mutableStateOf<Album?>(null) }
    var step by remember { mutableIntStateOf(1) }
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("folder") }
    val parent = stack.lastOrNull()
    fun back() {
        if (step == 2) step = 1 else if (stack.isNotEmpty()) {
            stack = stack.dropLast(1); selected = stack.lastOrNull()
        } else onDismiss()
    }
    BackHandler { back() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(0.86f).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                Column {
                    Text("Step $step of 2", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    Text(if (step == 1) parent?.label ?: "Choose an album" else "Name and icon", style = MaterialTheme.typography.titleLarge)
                }
            }
            AnimatedContent(targetState = step to stack, modifier = Modifier.weight(1f),
                transitionSpec = {
                    if (targetState.first > initialState.first || (targetState.first == initialState.first && targetState.second.size > initialState.second.size))
                        (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it } + fadeOut())
                    else (slideInHorizontally { -it } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
                }, label = "albumShortcutPicker") { target ->
                if (target.first == 1) {
                    val level = target.second.lastOrNull()?.let(children) ?: albums
                    LazyVerticalGrid(columns = GridCells.Adaptive(100.dp), contentPadding = PaddingValues(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(level, key = { it.id }) { album ->
                            val chosen = selected?.id == album.id
                            val childAlbums = children(album)
                            val shape = RoundedCornerShape(16.dp)
                            Surface(shape = shape, color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                                Column(Modifier.combinedClickable(
                                    onClick = {
                                        selected = album
                                        if (childAlbums.isNotEmpty()) stack = stack + album
                                    },
                                    onLongClick = { selected = album },
                                ).padding(6.dp)) {
                                    LocalMediaImageRenderer.current.RenderImage(
                                        model = album.uri, contentDescription = album.label, contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape), signature = album,
                                    )
                                    Text(album.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    if (childAlbums.isNotEmpty()) Text("Subfolders", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(name, { name = it }, label = { Text("Shortcut name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text("Icon", style = MaterialTheme.typography.titleMedium)
                        LazyVerticalGrid(columns = GridCells.Adaptive(84.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(navigationShortcutIcons, key = { it.first }) { (key, label) ->
                                val spec = NavigationButtonSpec(NavigationButtonKind.ALBUM, selected?.id, name, key)
                                FilterChip(selected = icon == key, onClick = { icon = key }, label = { Text(label, maxLines = 1) },
                                    leadingIcon = { Icon(spec.navigationIcon(), null, Modifier.size(18.dp)) })
                            }
                        }
                    }
                }
            }
            Text(if (step == 1) selected?.let { "Selected: ${it.label}" } ?: "No album selected" else selected?.label.orEmpty(),
                modifier = Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = {
                val album = selected ?: return@Button
                if (step == 1) { name = album.relativePath.trim('/').substringAfterLast('/').ifBlank { album.label }; step = 2 }
                else onSave(NavigationButtonSpec(NavigationButtonKind.ALBUM, album.id, name.trim(), icon))
            }, enabled = selected != null && selected?.id !in existing && (step == 1 || name.isNotBlank()),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) { Text(if (step == 1) "Continue" else "Save") }
        }
    }
}
