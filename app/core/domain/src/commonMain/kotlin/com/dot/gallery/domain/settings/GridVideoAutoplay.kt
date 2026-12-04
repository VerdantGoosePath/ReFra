package com.dot.gallery.domain.settings

import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

@Serializable enum class GridVideoMode { START, POSITION, CLIPS, FRAMES }
@Serializable enum class GridVideoUnit { DEFAULT, PERCENT, SECONDS }

@Serializable
data class GridVideoTime(
    val percent: Float,
    val seconds: Float,
    val unit: GridVideoUnit = GridVideoUnit.DEFAULT,
) {
    fun usesSeconds(defaultSeconds: Boolean) = when (unit) {
        GridVideoUnit.DEFAULT -> defaultSeconds
        GridVideoUnit.PERCENT -> false
        GridVideoUnit.SECONDS -> true
    }
    fun millis(duration: Long, defaultSeconds: Boolean): Long {
        val value = if (usesSeconds(defaultSeconds)) seconds.toDouble() * 1000
            else duration.toDouble() * percent.coerceIn(0.1f, 99.9f) / 100
        return if (value.isFinite()) value.roundToLong().coerceIn(1L, duration.coerceAtLeast(1L)) else 1L
    }
}

@Serializable
data class GridVideoAutoplay(
    val enabled: Boolean = false,
    val maximum: Int = 1,
    val followScroll: Boolean = false,
    val selected: Boolean = true,
    val mode: GridVideoMode = GridVideoMode.START,
    val useSeconds: Boolean = false,
    val start: GridVideoTime = GridVideoTime(5f, 5f),
    val interval: GridVideoTime = GridVideoTime(10f, 10f),
    val clip: GridVideoTime = GridVideoTime(2f, 2f),
    val frameHold: Float = 2f,
    val clipTransition: Boolean = true,
    val clipTransitionSeconds: Float = 0.3f,
    val frameTransition: Boolean = true,
    val frameTransitionSeconds: Float = 0.3f,
) {
    fun plan(duration: Long): GridVideoPlan {
        val length = duration.coerceAtLeast(1L)
        val from = if (mode == GridVideoMode.START) 0L
            else start.millis(length, useSeconds).coerceAtMost((length - 1).coerceAtLeast(0L))
        val step = interval.millis(length, useSeconds)
        return GridVideoPlan(from, step, clip.millis(length, useSeconds).coerceAtMost(step), length)
    }
    fun transitionMillis(): Int = when (mode) {
        GridVideoMode.CLIPS -> if (clipTransition) clipTransitionSeconds else 0f
        GridVideoMode.FRAMES -> if (frameTransition) frameTransitionSeconds else 0f
        else -> 0f
    }.let { if (it.isFinite()) (it.coerceIn(0f, 3f) * 1000).toInt() else 0 }
}
data class GridVideoPlan(val start: Long, val interval: Long, val clip: Long, val duration: Long) {
    fun next(position: Long): Long = if (position >= duration - interval) start else position + interval
}

/** Only visible video IDs are eligible; selection order wins over viewport distance. */
fun gridAutoplayIds(config: GridVideoAutoplay, visibleByDistance: List<Long>, selection: Set<Long>): Set<Long> {
    if (!config.enabled) return emptySet()
    val visible = visibleByDistance.toHashSet()
    return buildList {
        if (config.selected) addAll(selection.filter { it in visible })
        if (config.followScroll) addAll(visibleByDistance)
    }.distinct().take(config.maximum.coerceIn(1, 10)).toSet()
}
