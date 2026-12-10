package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PageIndicatorMathTest {

    private val delta = 0.0001f

    @Test
    fun theDotSettlesNearAPageAndSpansTwoInBetween() {
        assertEquals(1f, PageIndicatorMath.dotTarget(1.05f, 4), delta)
        assertEquals(1.5f, PageIndicatorMath.dotTarget(1.2f, 4), delta)
        assertEquals(1.5f, PageIndicatorMath.dotTarget(1.8f, 4), delta)
        assertEquals(2f, PageIndicatorMath.dotTarget(1.95f, 4), delta)
        assertEquals(3f, PageIndicatorMath.dotTarget(3f, 4), delta)
    }

    @Test
    fun aWrapFromTheLastPageSwitchesEndsHalfWay() {
        assertEquals(2f, PageIndicatorMath.dotTarget(2.3f, 3), delta)
        assertEquals(0f, PageIndicatorMath.dotTarget(2.7f, 3), delta)
    }

    @Test
    fun theDotWalksHalfAPageAtATime() {
        assertEquals(0.5f, PageIndicatorMath.nextDotStop(0f, 1f), delta)
        assertEquals(1f, PageIndicatorMath.nextDotStop(0.5f, 1f), delta)
        assertEquals(1.5f, PageIndicatorMath.nextDotStop(2f, 1f), delta)
        // Off the half-page grid it still lands on the target, never past it.
        assertEquals(1f, PageIndicatorMath.nextDotStop(0.63f, 1f), delta)
        // The wrap between the ends goes straight across.
        assertEquals(0f, PageIndicatorMath.nextDotStop(4f, 0f), delta)
    }

    @Test
    fun theDotStretchesOntoTheNextPageThenLetsGo() {
        val out = FloatArray(2)
        // On page 1: a plain dot around its centre, 12 along.
        PageIndicatorMath.dotSpan(1f, 4f, 12f, out)
        assertEquals(8f, out[0], delta)
        assertEquals(16f, out[1], delta)
        // Half way: from page 1's left edge to page 2's right edge.
        PageIndicatorMath.dotSpan(1.5f, 4f, 12f, out)
        assertEquals(8f, out[0], delta)
        assertEquals(28f, out[1], delta)
        // Three quarters: the left edge half way across.
        PageIndicatorMath.dotSpan(1.75f, 4f, 12f, out)
        assertEquals(14f, out[0], delta)
        assertEquals(28f, out[1], delta)
    }

    @Test
    fun manyDotsShrinkToFitTheRoom() {
        // 5 dots, 12 apart, radius 4, the current one 1.5 times: 60 wide,
        // so they fit 300 as they are.
        assertEquals(1f, PageIndicatorMath.dotFit(5, 4f, 12f, 300f), delta)
        // 40 dots: 39 * 12 + 12 = 480 wide, shrunk to 300.
        val fit = PageIndicatorMath.dotFit(40, 4f, 12f, 300f)
        assertEquals(300f / 480f, fit, delta)
        assertEquals(300f, 39 * 12f * fit + 12f * fit, 0.01f)
    }

    @Test
    fun theRowIsCentredAndShrinksOnlyWhenItMust() {
        // 5 pages at density 1 across 400: radius 4, 12 apart, centred.
        val few = PageIndicatorMath.dotRow(5, 400f, 1f)
        assertEquals(4f, few.radius, delta)
        assertEquals(12f, few.spacing, delta)
        assertEquals(176f, few.firstX, delta)
        // 40 pages across 400: 368 of room for 480, so a smaller row.
        val many = PageIndicatorMath.dotRow(40, 400f, 1f)
        assertEquals(4f * 368f / 480f, many.radius, delta)
        assertEquals(16f + 1.5f * many.radius, many.firstX, 0.01f)
    }

    @Test
    fun aTapFindsTheDotWhoseSlotItIsIn() {
        // 4 dots from 100, 12 apart: slots 94-106, 106-118, 118-130, 130-142.
        assertEquals(0, PageIndicatorMath.dotAt(100f, 100f, 12f, 4))
        assertEquals(0, PageIndicatorMath.dotAt(95f, 100f, 12f, 4))
        assertEquals(1, PageIndicatorMath.dotAt(107f, 100f, 12f, 4))
        assertEquals(3, PageIndicatorMath.dotAt(141f, 100f, 12f, 4))
        // Past either end of the row: no dot.
        assertEquals(-1, PageIndicatorMath.dotAt(93f, 100f, 12f, 4))
        assertEquals(-1, PageIndicatorMath.dotAt(143f, 100f, 12f, 4))
    }

    @Test
    fun theGlidingMarksComeInFromTheOtherEndOnAWrap() {
        assertEquals(2.4f, PageIndicatorMath.wrapped(2.4f, 3), delta)
        assertEquals(-0.4f, PageIndicatorMath.wrapped(2.6f, 3), delta)
    }

    @Test
    fun theLineRunsFromEndToEnd() {
        assertEquals(0f, PageIndicatorMath.lineLeft(0f, 3, 900f), delta)
        assertEquals(300f, PageIndicatorMath.lineLeft(1f, 3, 900f), delta)
        assertEquals(600f, PageIndicatorMath.lineLeft(2f, 3, 900f), delta)
        assertEquals(0f, PageIndicatorMath.lineLeft(0f, 1, 900f), delta)
    }
}
