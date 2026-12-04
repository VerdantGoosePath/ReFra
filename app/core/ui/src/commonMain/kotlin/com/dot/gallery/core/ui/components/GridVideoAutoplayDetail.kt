package com.dot.gallery.core.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.SettingsEntity
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.settings.*
import kotlinx.coroutines.delay

@Composable
fun GridVideoAutoplayDetail() {
    var config by rememberPreference(SettingsKeys.gridVideoAutoplay)
    SwitchPreferenceDetailScreen(
        title = "Autoplay videos in grid",
        description = "Play muted previews of local videos without opening the viewer.",
        isChecked = config.enabled,
        onCheckedChange = { config = config.copy(enabled = it) },
        preview = { GridVideoModePreview(config.mode, it && config.enabled) },
        customContent = { if (config.enabled) GridVideoAutoplayControls() },
    )
}

@Composable
fun GridVideoAutoplayControls(showMaster: Boolean = false) {
    var config by rememberPreference(SettingsKeys.gridVideoAutoplay)
    @Composable fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        SettingsItem(item = SettingsEntity.SwitchPreference(title = title, isChecked = checked, onCheck = onChange))
    }
    if (showMaster) Toggle("Autoplay videos in grid", config.enabled) { config = config.copy(enabled = it) }
    if (!config.enabled) return
    ExactValueSlider("Simultaneous videos", config.maximum.toFloat(), 1f, 3f, 1f, 10f, "", integer = true) {
        config = config.copy(maximum = it.toInt().coerceIn(1, 10))
    }
    Toggle("Autoplay videos nearest the viewport centre", config.followScroll) { config = config.copy(followScroll = it) }
    Toggle("Autoplay selected videos", config.selected) { config = config.copy(selected = it) }
    Text("Selected videos take priority in selection order. Centre-based previews start when scrolling settles.",
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
    Text("Preview method", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
    GridVideoMode.entries.forEach { mode ->
        val label = when (mode) {
            GridVideoMode.START -> "Play from the start"
            GridVideoMode.POSITION -> "Play from a chosen position"
            GridVideoMode.CLIPS -> "Play clips at intervals"
            GridVideoMode.FRAMES -> "Show frames at intervals"
        }
        val description = when (mode) {
            GridVideoMode.START -> "Play continuously from the beginning."
            GridVideoMode.POSITION -> "Skip the opening portion and play continuously."
            GridVideoMode.CLIPS -> "Play short segments, jumping forward between them."
            GridVideoMode.FRAMES -> "Hold individual frames sampled throughout the video."
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = config.mode == mode, onClick = { config = config.copy(mode = mode) })
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
            GridVideoModePreview(mode, config.mode == mode)
        }
    }
    if (config.mode != GridVideoMode.START) {
        Toggle("Use seconds instead of percentages", config.useSeconds) { config = config.copy(useSeconds = it) }
        GridVideoTimeControl("Start position", config.start, config.useSeconds, 1f, 99f, 1f) { config = config.copy(start = it) }
    }
    if (config.mode == GridVideoMode.CLIPS || config.mode == GridVideoMode.FRAMES) {
        GridVideoTimeControl("Skip interval", config.interval, config.useSeconds, 1f, 99f, 1f) { config = config.copy(interval = it) }
        if (config.mode == GridVideoMode.CLIPS) {
            GridVideoTimeControl("Clip length", config.clip, config.useSeconds, 0.1f,
                config.interval.percent.coerceIn(0.1f, 99.9f), 0.1f, config.interval.seconds.coerceAtLeast(0.1f)) {
                config = config.copy(clip = it)
            }
            Toggle("Animate clip transitions", config.clipTransition) { config = config.copy(clipTransition = it) }
            if (config.clipTransition) ExactValueSlider("Transition length", config.clipTransitionSeconds, 0.1f, 3f, 0.1f, 3f, "s") {
                config = config.copy(clipTransitionSeconds = it)
            }
        } else {
            ExactValueSlider("Frame hold", config.frameHold, 0.5f, 10f, 0.5f, 10f, "s") { config = config.copy(frameHold = it) }
            Toggle("Animate frame transitions", config.frameTransition) { config = config.copy(frameTransition = it) }
            if (config.frameTransition) ExactValueSlider("Transition length", config.frameTransitionSeconds, 0.1f, 3f, 0.1f, 3f, "s") {
                config = config.copy(frameTransitionSeconds = it)
            }
        }
    }
}

@Composable
private fun GridVideoTimeControl(title: String, time: GridVideoTime, defaultSeconds: Boolean,
    min: Float, max: Float, step: Float, secondsLimit: Float = 3600f, onChange: (GridVideoTime) -> Unit) {
    val seconds = time.usesSeconds(defaultSeconds)
    val unitChooser: @Composable () -> Unit = {
        var units by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { units = true }) { Text(if (seconds) "Seconds ▾" else "Percent ▾") }
            DropdownMenu(expanded = units, onDismissRequest = { units = false }) {
                GridVideoUnit.entries.forEach { unit ->
                    DropdownMenuItem(text = { Text(when(unit) {
                        GridVideoUnit.DEFAULT -> "Use global unit"
                        GridVideoUnit.PERCENT -> "Percent"
                        GridVideoUnit.SECONDS -> "Seconds"
                    }) }, onClick = { onChange(time.copy(unit = unit)); units = false })
                }
            }
        }
    }
    if (seconds) {
        val upper = minOf(120f, secondsLimit).coerceAtLeast(0.1f)
        ExactValueSlider(title, time.seconds, 0.1f, upper, 0.1f, secondsLimit.coerceAtLeast(upper), "s", manualEntryContent = unitChooser) {
            onChange(time.copy(seconds = it))
        }
    } else {
        val upper = max.coerceAtLeast(min)
        val manualMax = if (step == 0.1f) upper else 99.9f
        ExactValueSlider(title, time.percent, min, upper, step, manualMax, "%", manualMin = 0.1f, manualEntryContent = unitChooser) {
            onChange(time.copy(percent = it))
        }
    }
}

@Composable
private fun GridVideoModePreview(mode: GridVideoMode, animate: Boolean) {
    var frame by remember(mode, animate) { mutableIntStateOf(0) }
    LaunchedEffect(mode, animate) {
        if (animate) while (true) {
            delay(if (mode == GridVideoMode.FRAMES) 900L else 240L)
            frame = (frame + 1) % 12
        }
    }
    val offset = when (mode) {
        GridVideoMode.START -> frame
        GridVideoMode.POSITION -> 3 + frame / 2
        GridVideoMode.CLIPS -> (frame / 3) * 3 + frame % 3
        GridVideoMode.FRAMES -> (frame * 3) % 12
    }.coerceIn(0, 11)
    Box(Modifier.size(84.dp, 58.dp).clip(RoundedCornerShape(10.dp))) {
        Crossfade(targetState = (offset / 3) % 4) { photo -> PreviewPhoto(photo, Modifier.fillMaxSize()) }
        if (!animate || mode != GridVideoMode.FRAMES) Icon(Icons.Filled.PlayArrow, null, Modifier.align(Alignment.Center).size(22.dp), tint = androidx.compose.ui.graphics.Color.White)
        LinearProgressIndicator(progress = { (offset + 1) / 12f }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth())
    }
}
