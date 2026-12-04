package com.dot.gallery.app.presentation.mediaview

/** Normal viewer paging only; the slideshow owns a separate playlist. */
internal enum class ViewerSwipeOrder { ORIGINAL, SHUFFLED, PORTRAIT_FIRST, LANDSCAPE_FIRST }

/** A seeded, stable per-ID permutation avoids reshuffling surviving pages when a source updates. */
private fun shuffleKey(id: Long, seed: Long): Long {
    var value = id xor seed
    value = (value xor (value ushr 30)) * -4658895280553007687L
    value = (value xor (value ushr 27)) * -7723592293110705685L
    return value xor (value ushr 31)
}

internal fun <T> buildViewerSwipeOrder(
    source: List<T>,
    order: ViewerSwipeOrder,
    seed: Long = 0L,
    ratios: Map<Long, Float> = emptyMap(),
    idOf: (T) -> Long,
): List<T> = when (order) {
    ViewerSwipeOrder.ORIGINAL -> source
    ViewerSwipeOrder.SHUFFLED -> source.sortedBy { shuffleKey(idOf(it), seed) }
    ViewerSwipeOrder.PORTRAIT_FIRST, ViewerSwipeOrder.LANDSCAPE_FIRST -> {
        val portraitFirst = order == ViewerSwipeOrder.PORTRAIT_FIRST
        val first = ArrayList<T>()
        val second = ArrayList<T>()
        val unknown = ArrayList<T>()
        for (item in source) {
            val ratio = ratios[idOf(item)]
            when {
                ratio == null || !ratio.isFinite() || ratio <= 0f -> unknown.add(item)
                (ratio < 1f) == portraitFirst -> first.add(item)
                else -> second.add(item)
            }
        }
        first + second + unknown
    }
}
