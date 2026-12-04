package com.dot.gallery.domain.util

import com.dot.gallery.domain.settings.*
import org.junit.Assert.*
import org.junit.Test

class GridVideoAutoplayTest {
    @Test fun selectedPriorityAndBound() {
        val config = GridVideoAutoplay(enabled = true, maximum = 2, followScroll = true)
        assertEquals(listOf(3L, 2L), gridAutoplayIds(config, listOf(1L, 2L, 3L), linkedSetOf(3L, 99L, 2L)).toList())
        assertEquals(setOf(1L, 2L), gridAutoplayIds(config.copy(selected = false), listOf(1L, 2L, 3L), linkedSetOf(3L)))
        assertTrue(gridAutoplayIds(config.copy(enabled = false), listOf(1L), setOf(1L)).isEmpty())
    }

    @Test fun unitsAndShortVideos() {
        val plan = GridVideoAutoplay(mode = GridVideoMode.CLIPS,
            start = GridVideoTime(25f, 90f), interval = GridVideoTime(20f, 20f),
            clip = GridVideoTime(40f, 40f)).plan(10000)
        assertEquals(2500L, plan.start)
        assertEquals(2000L, plan.interval)
        assertEquals(2000L, plan.clip)
        assertEquals(4500L, plan.next(plan.start))
        assertEquals(plan.start, plan.next(9000L))
        val short = GridVideoAutoplay(mode = GridVideoMode.FRAMES, useSeconds = true).plan(100)
        assertEquals(99L, short.start)
        assertEquals(100L, short.interval)
        assertEquals(short.start, short.next(short.start))
    }
}
