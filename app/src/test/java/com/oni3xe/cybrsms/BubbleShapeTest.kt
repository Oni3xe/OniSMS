package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.ui.bubbleOutline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BubbleShapeTest {
    private val w = 200f
    private val h = 80f
    private val cut = 12f
    private val tail = 10f

    @Test
    fun receivedTailIsADownwardRightAngleUnderTheOuterBottomCorner() {
        val points = pts(bubbleOutline(w, h, cut, tail, mirror = false))
        val bodyBottom = h - tail
        assertTrue(points.any { near(it, cut, 0f) })
        assertTrue(points.any { near(it, 0f, cut) })
        assertFalse(points.any { near(it, 0f, 0f) })
        assertTrue(points.any { near(it, w, 0f) })
        assertTrue(points.any { near(it, w, bodyBottom - cut) })
        assertTrue(points.any { near(it, w - cut, bodyBottom) })
        assertFalse(points.any { near(it, w, bodyBottom) })
        val corner = 0f to bodyBottom
        val tip = 0f to h
        val inner = tail to bodyBottom
        assertTrue(points.any { near(it, corner.first, corner.second) })
        assertTrue(points.any { near(it, tip.first, tip.second) })
        assertTrue(points.any { near(it, inner.first, inner.second) })
        assertEquals(tail, tip.second - corner.second, 0.01f)
        assertEquals(tail, inner.first - corner.first, 0.01f)
        assertEquals(0f, tip.first - corner.first, 0.01f)
        assertEquals(abs(tip.first - inner.first), abs(tip.second - inner.second), 0.01f)
        assertTrue(points.any { near(it, 0f, cut) })
        assertEquals(h, points.maxOf { it.second }, 0.01f)
        assertEquals(0f, points.minOf { it.first }, 0.01f)
        assertEquals(w, points.maxOf { it.first }, 0.01f)
        assertTrue(points.all { it.first >= -0.01f && it.first <= w + 0.01f && it.second >= -0.01f && it.second <= h + 0.01f })
    }

    @Test
    fun sentTailIsTheMirrorOnTheScreenEdgeSide() {
        val received = pts(bubbleOutline(w, h, cut, tail, mirror = false))
        val sent = pts(bubbleOutline(w, h, cut, tail, mirror = true))
        val reflected = received.map { (x, y) -> (w - x) to y }.sortedWith(pointOrder)
        assertEquals(reflected, sent.sortedWith(pointOrder))
        val bodyBottom = h - tail
        assertTrue(sent.any { near(it, w, h) })
        assertTrue(sent.any { near(it, w, bodyBottom) })
        assertTrue(sent.any { near(it, w - tail, bodyBottom) })
        assertFalse(sent.any { near(it, w, 0f) })
        assertFalse(sent.any { near(it, 0f, bodyBottom) })
        assertTrue(sent.any { near(it, 0f, 0f) })
        assertEquals(h, sent.maxOf { it.second }, 0.01f)
        assertTrue(sent.all { it.second <= h + 0.01f && it.first <= w + 0.01f && it.first >= -0.01f })
    }

    @Test
    fun tailStaysInsideTheBoxOnAShortBubble() {
        val shortW = 48f
        val shortH = 28f
        val points = pts(bubbleOutline(shortW, shortH, cut, tail, mirror = false))
        assertEquals(shortH, points.maxOf { it.second }, 0.01f)
        assertEquals(0f, points.minOf { it.second }, 0.01f)
        assertTrue(points.all { it.first >= -0.01f && it.first <= shortW + 0.01f })
        val tip = points.maxBy { it.second }
        assertEquals(0f, tip.first, 0.01f)
        val body = points.filter { near(it, it.first, it.second) && it.second < shortH - 1f }
        assertTrue(body.isNotEmpty())
        assertTrue(tip.second > body.maxOf { it.second })
    }

    private fun pts(raw: FloatArray): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>(raw.size / 2)
        var i = 0
        while (i < raw.size) {
            out += raw[i] to raw[i + 1]
            i += 2
        }
        return out
    }

    private fun near(point: Pair<Float, Float>, x: Float, y: Float): Boolean =
        abs(point.first - x) < 0.01f && abs(point.second - y) < 0.01f

    private val pointOrder = compareBy<Pair<Float, Float>> { it.first }.thenBy { it.second }
}
