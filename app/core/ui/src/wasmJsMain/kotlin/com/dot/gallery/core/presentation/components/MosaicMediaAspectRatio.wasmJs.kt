package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.Composable
import com.dot.gallery.domain.model.Media

@Composable
internal actual fun rememberMosaicMediaAspectRatio(media: Media, fallback: Float): Float = fallback
