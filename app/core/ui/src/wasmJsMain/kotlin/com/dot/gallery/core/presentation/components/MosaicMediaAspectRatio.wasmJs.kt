package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import com.dot.gallery.domain.model.Media

@Composable
internal actual fun rememberMosaicMediaAspectRatios(media: List<Media>, enabled: Boolean): State<Map<Long, Float>?> =
    remember { mutableStateOf(emptyMap<Long, Float>()) }
