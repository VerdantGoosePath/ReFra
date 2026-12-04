package com.dot.gallery.core.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.dot.gallery.domain.settings.AlbumControlScope
import com.dot.gallery.domain.settings.AlbumVisualControls
import com.dot.gallery.domain.settings.PrefKey
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.domain.settings.SettingsStore
import com.dot.gallery.domain.settings.exactVisual
import com.dot.gallery.domain.settings.putVisual
import com.dot.gallery.domain.settings.visualFor
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val visualNames = setOf(
    SettingsKeys.timelineLayoutType.name, SettingsKeys.mosaicActualAspectRatio.name,
    SettingsKeys.thumbnailAppearance.name, SettingsKeys.albumAppearance.name,
    SettingsKeys.showMediaLabels.name, SettingsKeys.mediaLabelsOnThumbnail.name,
    SettingsKeys.mediaLabelFontSize.name, SettingsKeys.labelEllipsisPosition.name,
    SettingsKeys.mergedSubfoldersStyle.name, SettingsKeys.albumLabelsOnCover.name,
    SettingsKeys.albumLabelShowCount.name, SettingsKeys.allowGifAnimation.name,
    SettingsKeys.gridVideoAutoplay.name,
)

class AlbumVisualSettingsStore(
    private val base: SettingsStore,
    val scope: AlbumControlScope,
) : SettingsStore by base {
    private val mutex = Mutex()
    val records = base.observe(SettingsKeys.albumVisualControls)
    override fun <T> observe(key: PrefKey<T>) =
        if (key.name !in visualNames) base.observe(key)
        else combine(base.observe(key), records) { global, overrides ->
            overrides.visualFor(scope)[key.name]?.let(key::decode) ?: global
        }.distinctUntilChanged()

    override suspend fun <T> put(key: PrefKey<T>, value: T) {
        if (key.name !in visualNames) { base.put(key, value); return }
        mutex.withLock {
            val list = records.first()
            val old = list.exactVisual(scope) ?: AlbumVisualControls(scope)
            if (!old.remember) base.put(key, value)
            else base.put(SettingsKeys.albumVisualControls,
                list.putVisual(old.copy(scope = scope, values = old.values + (key.name to key.encode(value)))))
        }
    }

    suspend fun updateScope(remember: Boolean? = null, descendants: Boolean? = null) {
        mutex.withLock {
            val list = records.first()
            val old = list.exactVisual(scope) ?: AlbumVisualControls(scope)
            base.put(SettingsKeys.albumVisualControls, list.putVisual(old.copy(
                scope = scope, remember = remember ?: old.remember, descendants = descendants ?: old.descendants,
                values = if (remember == false) emptyMap() else old.values,
            )))
        }
    }
    override suspend fun snapshot(): Map<String, String> = base.snapshot() + records.first().visualFor(scope)
}

val LocalAlbumVisualSettings = compositionLocalOf<AlbumVisualSettingsStore?> { null }

@Composable
fun ProvideAlbumVisualSettings(scope: AlbumControlScope, content: @Composable () -> Unit) {
    val base = checkNotNull(LocalSettingsStore.current)
    val baseSnapshot = LocalPreferenceSnapshot.current
    val records by rememberPreference(SettingsKeys.albumVisualControls)
    val store = remember(base, scope) { AlbumVisualSettingsStore(base, scope) }
    val snapshot = remember(baseSnapshot, records, scope) { baseSnapshot + records.visualFor(scope) }
    CompositionLocalProvider(LocalSettingsStore provides store, LocalPreferenceSnapshot provides snapshot,
        LocalAlbumVisualSettings provides store, content = content)
}
