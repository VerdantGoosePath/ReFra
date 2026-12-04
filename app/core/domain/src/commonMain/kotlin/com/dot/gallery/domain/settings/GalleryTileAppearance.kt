package com.dot.gallery.domain.settings

import kotlinx.serialization.Serializable

@Serializable enum class TileSpacing { NONE, COMPACT, COMFORTABLE, SPACIOUS, CUSTOM }
@Serializable enum class TileRoundness { SQUARE, SOFT, ROUNDED, ROUND, CUSTOM }

@Serializable
data class GalleryTileAppearance(
    val spacing: TileSpacing = TileSpacing.COMPACT,
    val roundness: TileRoundness = TileRoundness.SQUARE,
    val customSpacingDp: Float = 1f,
    val customCornerDp: Float = 0f,
) {
    fun spacingDp(albums: Boolean): Float = when (spacing) {
        TileSpacing.NONE -> 0f
        TileSpacing.COMPACT -> if (albums) 2f else 1f
        TileSpacing.COMFORTABLE -> if (albums) 4f else 2f
        TileSpacing.SPACIOUS -> if (albums) 8f else 4f
        TileSpacing.CUSTOM -> customSpacingDp.takeIf { it.isFinite() }?.coerceIn(0f, 32f) ?: 1f
    }
    fun cornerDp(albums: Boolean): Float = when (roundness) {
        TileRoundness.SQUARE -> 0f
        TileRoundness.SOFT -> if (albums) 8f else 6f
        TileRoundness.ROUNDED -> if (albums) 16f else 14f
        TileRoundness.ROUND -> 28f
        TileRoundness.CUSTOM -> customCornerDp.takeIf { it.isFinite() }?.coerceIn(0f, 64f) ?: 0f
    }
    companion object {
        val albumDefault = GalleryTileAppearance(TileSpacing.SPACIOUS, TileRoundness.ROUNDED, 8f, 16f)
    }
}
