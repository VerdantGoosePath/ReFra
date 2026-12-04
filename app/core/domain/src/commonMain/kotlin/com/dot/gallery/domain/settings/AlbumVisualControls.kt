package com.dot.gallery.domain.settings

import kotlinx.serialization.Serializable

@Serializable
data class AlbumVisualControls(
    val scope: AlbumControlScope,
    val values: Map<String, String> = emptyMap(),
    val remember: Boolean = true,
    val descendants: Boolean = true,
)

fun List<AlbumVisualControls>.exactVisual(scope: AlbumControlScope): AlbumVisualControls? =
    lastOrNull { it.scope.matches(scope) }

fun List<AlbumVisualControls>.visualFor(scope: AlbumControlScope): Map<String, String> {
    val exact = exactVisual(scope)
    if (exact?.remember == false) return emptyMap()
    val result = mutableMapOf<String, String>()
    filter { it.remember && it.descendants && it.scope.isAncestorOf(scope) }
        .sortedBy { it.scope.path.length }.forEach { result.putAll(it.values) }
    if (exact != null) result.putAll(exact.values)
    return result
}

fun List<AlbumVisualControls>.putVisual(value: AlbumVisualControls): List<AlbumVisualControls> =
    filterNot { it.scope.matches(value.scope) } + value
