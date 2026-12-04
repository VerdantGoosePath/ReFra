package com.dot.gallery.domain.settings

import kotlinx.serialization.Serializable

@Serializable
enum class NavigationButtonKind { TIMELINE, LIBRARY, FAVORITES, SETTINGS, ALBUM }

/** A route-independent destination; album identity is never inferred from a display label. */
@Serializable
data class NavigationButtonSpec(
    val kind: NavigationButtonKind,
    val albumId: Long? = null,
    val label: String = "",
    val icon: String = "folder",
) {
    val key: String get() = if (kind == NavigationButtonKind.ALBUM) "album:$albumId" else kind.name
}

const val MAX_NAVIGATION_BUTTONS = 5

fun defaultNavigationButtons() = listOf(
    NavigationButtonSpec(NavigationButtonKind.TIMELINE),
    NavigationButtonSpec(NavigationButtonKind.LIBRARY),
)

fun List<NavigationButtonSpec>.validNavigationButtons(): List<NavigationButtonSpec> =
    filter { it.kind != NavigationButtonKind.ALBUM || (it.albumId != null && it.label.isNotBlank()) }
        .distinctBy { it.key }.take(MAX_NAVIGATION_BUTTONS).ifEmpty { defaultNavigationButtons() }
