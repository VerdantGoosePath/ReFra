package com.dot.gallery.core.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.dot.gallery.domain.settings.NavigationButtonKind
import com.dot.gallery.domain.settings.NavigationButtonSpec
import com.dot.gallery.ui.core.Icons as GalleryIcons
import com.dot.gallery.ui.core.icons.Library

val navigationShortcutIcons = listOf(
    "folder" to "Folder", "photo" to "Photo", "album" to "Album",
    "camera" to "Camera", "video" to "Video", "favorite" to "Heart",
    "star" to "Star", "pin" to "Pin", "download" to "Downloads",
    "work" to "Work", "home" to "Home",
)

fun NavigationButtonSpec.navigationIcon(): ImageVector = when (kind) {
    NavigationButtonKind.TIMELINE -> Icons.Outlined.Photo
    NavigationButtonKind.LIBRARY -> GalleryIcons.Library
    NavigationButtonKind.FAVORITES -> Icons.Outlined.FavoriteBorder
    NavigationButtonKind.SETTINGS -> Icons.Outlined.Settings
    NavigationButtonKind.ALBUM -> when (icon) {
        "photo" -> Icons.Outlined.Photo
        "album" -> Icons.Outlined.PhotoAlbum
        "camera" -> Icons.Outlined.PhotoCamera
        "video" -> Icons.Outlined.Videocam
        "favorite" -> Icons.Outlined.FavoriteBorder
        "star" -> Icons.Outlined.StarBorder
        "pin" -> Icons.Outlined.PushPin
        "download" -> Icons.Outlined.Download
        "work" -> Icons.Outlined.WorkOutline
        "home" -> Icons.Outlined.Home
        else -> Icons.Outlined.Folder
    }
}
