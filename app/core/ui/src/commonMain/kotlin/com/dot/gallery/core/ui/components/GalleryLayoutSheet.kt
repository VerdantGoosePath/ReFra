package com.dot.gallery.core.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import com.dot.gallery.core.presentation.components.ExpressiveSheet
import com.dot.gallery.core.presentation.components.GalleryDetailAction
import com.dot.gallery.core.presentation.components.GalleryPageTopBarAction
import com.dot.gallery.core.presentation.components.SheetHeader
import com.dot.gallery.core.presentation.components.SheetOptionRow
import com.dot.gallery.core.presentation.components.SheetRowTrailing
import com.dot.gallery.core.presentation.components.SheetSectionLabel
import com.dot.gallery.core.presentation.components.sheetRowPosition
import com.dot.gallery.core.ui.settings.LocalAlbumVisualSettings
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.core.ui.util.AppBottomSheetState
import com.dot.gallery.domain.model.AlbumViewType
import com.dot.gallery.domain.settings.PrefKey
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.domain.settings.TileSpacing
import com.dot.gallery.domain.settings.TileRoundness
import com.dot.gallery.domain.settings.exactVisual
import kotlinx.coroutines.launch

@Composable
fun GalleryLayoutAction(onClick: () -> Unit) {
    GalleryPageTopBarAction(icon = Icons.Outlined.GridView, contentDescription = "View and layout", onClick = onClick)
}

@Composable
fun GalleryLayoutPill(onClick: () -> Unit) {
    GalleryDetailAction(label = "View and layout", icon = Icons.Outlined.GridView, onClick = onClick)
}

@Composable
private fun <T> LayoutChoices(title: String, key: PrefKey<T>, options: List<Pair<T, String>>) {
    var selected by rememberPreference(key)
    SheetSectionLabel(title)
    options.forEachIndexed { i, (value, label) ->
        SheetOptionRow(title = label, position = sheetRowPosition(i, options.size),
            trailing = SheetRowTrailing.Radio(selected == value), onClick = { selected = value })
    }
}

@Composable
private fun LayoutSwitch(title: String, key: PrefKey<Boolean>) {
    var selected by rememberPreference(key)
    SheetOptionRow(title = title, trailing = SheetRowTrailing.Switch(selected), onClick = { selected = !selected })
}

@Composable
private fun TileControls(albums: Boolean) {
    val key = if (albums) SettingsKeys.albumAppearance else SettingsKeys.thumbnailAppearance
    var appearance by rememberPreference(key)
    val prefix = if (albums) "Album" else "Thumbnail"
    SheetSectionLabel("$prefix spacing")
    TileSpacing.entries.forEachIndexed { i, option ->
        SheetOptionRow(title = option.name.lowercase().replaceFirstChar { it.uppercase() },
            position = sheetRowPosition(i, TileSpacing.entries.size),
            trailing = SheetRowTrailing.Radio(appearance.spacing == option),
            onClick = { appearance = appearance.copy(spacing = option) })
    }
    if (appearance.spacing == TileSpacing.CUSTOM) ExactValueSlider("$prefix spacing",
        appearance.customSpacingDp, 0f, 16f, 0.5f, 32f, "dp") { appearance = appearance.copy(customSpacingDp = it) }
    SheetSectionLabel("$prefix corner roundness")
    TileRoundness.entries.forEachIndexed { i, option ->
        SheetOptionRow(title = option.name.lowercase().replaceFirstChar { it.uppercase() },
            position = sheetRowPosition(i, TileRoundness.entries.size),
            trailing = SheetRowTrailing.Radio(appearance.roundness == option),
            onClick = { appearance = appearance.copy(roundness = option) })
    }
    if (appearance.roundness == TileRoundness.CUSTOM) ExactValueSlider("$prefix corner roundness",
        appearance.customCornerDp, 0f, 32f, 0.5f, 64f, "dp") { appearance = appearance.copy(customCornerDp = it) }
}

@Composable
fun GalleryLayoutSheet(state: AppBottomSheetState, media: Boolean = false, albums: Boolean = false,
                       subfolders: Boolean = false, library: Boolean = false) {
    ExpressiveSheet(state, paneTitle = "View and layout") {
        SheetHeader("View and layout")
        if (media) {
            LayoutChoices("Media layout", SettingsKeys.timelineLayoutType, listOf("grid" to "Grid", "mosaic" to "Mosaic"))
            val layout by rememberPreference(SettingsKeys.timelineLayoutType)
            if (layout == "mosaic") LayoutSwitch("Use actual aspect ratio", SettingsKeys.mosaicActualAspectRatio)
            TileControls(false)
            LayoutSwitch("Animate GIFs", SettingsKeys.allowGifAnimation)
            GridVideoAutoplayControls(showMaster = true)
            SheetSectionLabel("Media labels")
            LayoutSwitch("Show media labels", SettingsKeys.showMediaLabels)
            val show by rememberPreference(SettingsKeys.showMediaLabels)
            if (show) {
                LayoutSwitch("Labels on thumbnails", SettingsKeys.mediaLabelsOnThumbnail)
                var size by rememberPreference(SettingsKeys.mediaLabelFontSize)
                ExactValueSlider("Font size", size, 7f, 28f, 0.5f, 56f, "sp") { size = it }
            }
        }
        if (albums) {
            if (library) {
                LayoutChoices("Album layout", SettingsKeys.albumViewType, listOf(AlbumViewType.GRID to "Grid", AlbumViewType.LIST to "List"))
                LayoutChoices("Pinned albums", SettingsKeys.pinnedAlbumsStyle, listOf("grid" to "Grid", "carousel" to "Carousel"))
                LayoutSwitch("Show pinned albums", SettingsKeys.showPinnedAlbums)
                LayoutSwitch("Show album sections", SettingsKeys.albumSectionsEnabled)
                LayoutSwitch("Show media type albums", SettingsKeys.showMediaTypeAlbums)
            }
            if (subfolders || library) LayoutChoices("Merged subfolders", SettingsKeys.mergedSubfoldersStyle,
                listOf("grid" to "Grid", "carousel" to "Carousel"))
            TileControls(true)
            SheetSectionLabel("Album labels")
            LayoutSwitch("Labels on album covers", SettingsKeys.albumLabelsOnCover)
            LayoutSwitch("Show item count", SettingsKeys.albumLabelShowCount)
        }
        LayoutChoices("Ellipsis position", SettingsKeys.labelEllipsisPosition,
            listOf("left" to "Left", "middle" to "Middle", "right" to "Right"))
        val store = LocalAlbumVisualSettings.current
        if (store != null) {
            val records by store.records.collectAsState(emptyList())
            val exact = records.exactVisual(store.scope)
            val remember = exact?.remember ?: true
            val descendants = exact?.descendants ?: true
            val scope = rememberCoroutineScope()
            SheetSectionLabel("Album-specific settings")
            SheetOptionRow(title = "Remember for this album", trailing = SheetRowTrailing.Switch(remember),
                onClick = { scope.launch { store.updateScope(remember = !remember) } })
            if (remember) SheetOptionRow(title = "Apply to descendant subfolders",
                summary = "More specific subfolder settings take precedence.",
                trailing = SheetRowTrailing.Switch(descendants),
                onClick = { scope.launch { store.updateScope(descendants = !descendants) } })
        }
    }
}
