package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import com.dot.gallery.domain.model.Media

/** Snapshot dimensions in batches before layout, never as a side effect of cell composition. */
@Composable
internal expect fun rememberMosaicMediaAspectRatios(media: List<Media>, enabled: Boolean): State<Map<Long, Float>?>
