package com.dot.gallery.domain.settings

import com.dot.gallery.domain.model.Album
import com.dot.gallery.domain.model.LastSort
import com.dot.gallery.domain.model.TimelineFilter
import kotlinx.serialization.Serializable

@Serializable
enum class AlbumGrouping { NONE, DATE, PATH }

/** One scope is either an exact album identity or a real directory on one storage volume. */
@Serializable
data class AlbumControlScope(val id: Long, val volume: String = "", val path: String = "") {
    companion object {
        fun of(id: Long, album: Album?): AlbumControlScope {
            if (album == null || album.cloudIdentity != null || album.mergesByName ||
                album.relativePath.startsWith("cloud/")) return AlbumControlScope(id)
            return AlbumControlScope(id, album.volume, album.relativePath.trim('/'))
        }
    }
    fun matches(other: AlbumControlScope): Boolean =
        id == other.id || (path.isNotEmpty() && path == other.path && volume == other.volume)
    fun isAncestorOf(other: AlbumControlScope): Boolean =
        path.isNotEmpty() && volume == other.volume && other.path.startsWith("$path/")
}

@Serializable
data class AlbumControls(
    val scope: AlbumControlScope,
    val sort: LastSort,
    val grouping: AlbumGrouping = AlbumGrouping.DATE,
    val filter: TimelineFilter = TimelineFilter(),
    val remember: Boolean = true,
    val descendants: Boolean = true,
)

fun List<AlbumControls>.resolve(scope: AlbumControlScope): AlbumControls? =
    lastOrNull { it.scope.matches(scope) } ?: filter {
        it.remember && it.descendants && it.scope.isAncestorOf(scope)
    }.maxByOrNull { it.scope.path.length }

fun List<AlbumControls>.put(value: AlbumControls): List<AlbumControls> =
    filterNot { it.scope.matches(value.scope) } + value
