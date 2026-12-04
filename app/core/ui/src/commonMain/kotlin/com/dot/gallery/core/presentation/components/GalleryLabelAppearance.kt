package com.dot.gallery.core.presentation.components
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.settings.SettingsKeys

@Composable
fun rememberGalleryLabelOverflow(): TextOverflow = when (rememberPreference(SettingsKeys.labelEllipsisPosition).value) {
    "left" -> TextOverflow.StartEllipsis
    "right" -> TextOverflow.Ellipsis
    else -> TextOverflow.MiddleEllipsis
}

fun mediaLabelHeight(fontSize: Float) =
    ((fontSize.takeIf { it.isFinite() }?.coerceIn(7f, 56f) ?: 14f) * 1.4f + 4f).dp
