package com.dot.gallery.core.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf

/** One route-scoped directional state, shared by the bottom navigation and top chrome. */
val LocalGalleryDirectionalScrollHidden = compositionLocalOf<State<Boolean>?> { null }

@Composable
fun galleryTopBarHidden(autoHide: Boolean, isScrolling: Boolean): Boolean =
    autoHide && (LocalGalleryDirectionalScrollHidden.current?.value ?: isScrolling)
