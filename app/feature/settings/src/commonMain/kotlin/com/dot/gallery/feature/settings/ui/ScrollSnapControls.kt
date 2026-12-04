package com.dot.gallery.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.Position
import com.dot.gallery.core.SettingsEntity
import com.dot.gallery.core.ui.components.SettingsItem
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.settings.PrefKey
import kotlin.math.roundToInt

@Composable
internal fun ScrollSnapControls(label: String, snapKey: PrefKey<Boolean>, sensitivityKey: PrefKey<Int>) {
    var snap by rememberPreference(snapKey)
    var sensitivity by rememberPreference(sensitivityKey)
    SettingsItem(item = SettingsEntity.SwitchPreference(
        title = "Snap ${label.lowercase()} open or closed",
        summary = "When disabled, the bar follows your scroll continuously.",
        isChecked = snap, onCheck = { snap = it }, screenPosition = Position.Alone,
    ))
    if (snap) {
        var draft by remember(sensitivity) { mutableFloatStateOf(sensitivity.coerceIn(0, 4).toFloat()) }
        val labels = listOf("Very low", "Low", "Medium", "High", "Very high")
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("$label sensitivity", style = MaterialTheme.typography.titleMedium)
            Text(labels[draft.roundToInt().coerceIn(0, 4)], style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = draft, onValueChange = { draft = it }, valueRange = 0f..4f, steps = 3,
                onValueChangeFinished = { sensitivity = draft.roundToInt().coerceIn(0, 4) })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(labels.first(), style = MaterialTheme.typography.labelSmall)
                Text(labels.last(), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
