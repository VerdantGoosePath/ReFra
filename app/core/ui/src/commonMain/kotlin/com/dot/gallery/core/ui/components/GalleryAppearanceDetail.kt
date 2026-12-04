package com.dot.gallery.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.SettingsEntity
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.settings.GalleryTileAppearance
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.domain.settings.TileRoundness
import com.dot.gallery.domain.settings.TileSpacing
import kotlin.math.roundToInt

private fun Float.decimalLabel(): String {
    val tenths = (this * 10f).roundToInt()
    return "${tenths / 10}.${kotlin.math.abs(tenths % 10)}"
}

@Composable
fun ExactValueSlider(title: String, value: Float, min: Float, max: Float, interval: Float,
                     manualMax: Float = max * 2f, suffix: String, manualMin: Float = min, integer: Boolean = false, manualEntryContent: (@Composable () -> Unit)? = null, onCommit: (Float) -> Unit) {
    var draft by remember(value) { mutableStateOf(value.takeIf { it.isFinite() }?.coerceIn(manualMin, manualMax) ?: min) }
    var showEntry by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { showEntry = true }) { Text(if (integer) draft.roundToInt().toString() else "${draft.decimalLabel()} $suffix") }
        }
        if (max > min) Slider(value = draft.coerceIn(min, max), onValueChange = { draft = it },
            valueRange = min..max, steps = (((max - min) / interval).roundToInt() - 1).coerceAtLeast(0),
            onValueChangeFinished = { onCommit((min + ((draft - min) / interval).roundToInt() * interval).coerceIn(min, max)) })
    }
    if (showEntry) {
        var entered by remember(suffix, value) { mutableStateOf(if (integer) draft.roundToInt().toString() else draft.decimalLabel()) }
        val parsed = entered.replace(',', '.').toFloatOrNull()
        val valid = parsed != null && parsed.isFinite() && parsed in manualMin..manualMax
        AlertDialog(onDismissRequest = { showEntry = false }, title = { Text(title) },
            text = { Column { manualEntryContent?.invoke(); OutlinedTextField(value = entered, onValueChange = { entered = it },
                label = { Text("${manualMin.decimalLabel()}–${manualMax.decimalLabel()} $suffix") },
                singleLine = true, isError = !valid) } },
            confirmButton = { TextButton(enabled = valid, onClick = {
                val exact = if (integer) parsed!!.roundToInt().toFloat() else (parsed!! * 10f).roundToInt() / 10f
                draft = exact; onCommit(exact); showEntry = false
            }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { showEntry = false }) { Text("Cancel") } })
    }
}

/** One definition for full-page and contextual appearance controls. */
fun tileAppearanceOptions(appearance: GalleryTileAppearance, spacing: Boolean): List<PreferenceOption<String>> =
    if (spacing) TileSpacing.entries.map {
        PreferenceOption(it.name, it.name.lowercase().replaceFirstChar { c -> c.uppercase() }, appearance.spacing == it)
    } else TileRoundness.entries.map {
        PreferenceOption(it.name, it.name.lowercase().replaceFirstChar { c -> c.uppercase() }, appearance.roundness == it)
    }

fun GalleryTileAppearance.withOption(spacing: Boolean, option: String) =
    if (spacing) copy(spacing = TileSpacing.valueOf(option)) else copy(roundness = TileRoundness.valueOf(option))

@Composable
fun TileCustomValue(appearance: GalleryTileAppearance, albums: Boolean, spacing: Boolean, onChange: (GalleryTileAppearance) -> Unit) {
    val prefix = if (albums) "Album" else "Thumbnail"
    if (spacing && appearance.spacing == TileSpacing.CUSTOM)
        ExactValueSlider("$prefix spacing", appearance.customSpacingDp, 0f, 16f, 0.5f, 32f, "dp") { onChange(appearance.copy(customSpacingDp = it)) }
    else if (!spacing && appearance.roundness == TileRoundness.CUSTOM)
        ExactValueSlider("$prefix corner roundness", appearance.customCornerDp, 0f, 32f, 0.5f, 64f, "dp") { onChange(appearance.copy(customCornerDp = it)) }
}

@Composable
fun GalleryAppearanceDetail(albums: Boolean, spacing: Boolean) {
    var appearance by rememberPreference(if (albums) SettingsKeys.albumAppearance else SettingsKeys.thumbnailAppearance)
    val title = (if (albums) "Album" else "Thumbnail") + if (spacing) " spacing" else " corner roundness"
    val options = tileAppearanceOptions(appearance, spacing)
    ChooserPreferenceDetailScreen(title = title,
        description = if (spacing) "Adjust the space between neighbouring covers in the grid." else "Adjust the radius of thumbnail corners.",
        options = options,
        onOptionSelected = { appearance = appearance.withOption(spacing, it) },
        optionPreview = { option -> GalleryTilePreview(appearance.withOption(spacing, option), albums) },
        customContent = { TileCustomValue(appearance, albums, spacing) { appearance = it } })
}

@Composable
fun GalleryTilePreview(appearance: GalleryTileAppearance, albums: Boolean) {
    val gap = (appearance.spacingDp(albums) * 0.5f).coerceAtMost(16f).dp
    val radius = (appearance.cornerDp(albums) * 0.5f).dp
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        repeat(2) { row -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(2) { col -> PreviewPhoto(row * 2 + col, Modifier.size(34.dp).clip(RoundedCornerShape(radius))) }
        } }
    }
}

@Composable
fun MediaLabelDetail() {
    var show by rememberPreference(SettingsKeys.showMediaLabels)
    var onThumbnail by rememberPreference(SettingsKeys.mediaLabelsOnThumbnail)
    var fontSize by rememberPreference(SettingsKeys.mediaLabelFontSize)
    SwitchPreferenceDetailScreen(title = "Show media labels",
        description = "Show the file name below each thumbnail or over the image.",
        isChecked = show, onCheckedChange = { show = it }, customContent = {
            if (show) {
                SettingsItem(item = SettingsEntity.SwitchPreference(title = "Labels on thumbnails",
                    isChecked = onThumbnail, onCheck = { onThumbnail = it }))
                ExactValueSlider("Font size", fontSize, 7f, 28f, 0.5f, 56f, "sp") { fontSize = it }
            }
        })
}

@Composable
fun EllipsisPositionDetail() {
    var position by rememberPreference(SettingsKeys.labelEllipsisPosition)
    ChooserPreferenceDetailScreen(title = "Ellipsis position",
        description = "Choose where truncated album and media names are shortened.",
        options = listOf("right", "middle", "left").map {
            PreferenceOption(it, it.replaceFirstChar { c -> c.uppercase() }, position == it)
        },
        onOptionSelected = { position = it },
        optionPreview = { option -> Text(when (option) {
            "left" -> "…filename.jpg"
            "right" -> "Long-file…"
            else -> "Long-…jpg"
        }, style = MaterialTheme.typography.bodyMedium) })
}
