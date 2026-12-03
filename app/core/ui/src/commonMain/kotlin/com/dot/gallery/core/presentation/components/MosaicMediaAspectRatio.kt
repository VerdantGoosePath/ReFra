package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.Composable
import com.dot.gallery.domain.model.Media

/** Platform-specific dimensions, with indexed metadata as the fallback. */
@Composable
internal expect fun rememberMosaicMediaAspectRatio(media: Media, fallback: Float): Float
