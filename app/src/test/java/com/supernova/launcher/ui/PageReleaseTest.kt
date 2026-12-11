package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PageReleaseTest {

    private val minFling = 1500f

    private fun target(start: Int, position: Float, velocity: Float, count: Int = 5) =
        PageRelease.target(start, position, velocity, minFling, count)

    @Test
    fun aSlowReleaseTurnsOnlyPastAThirdOfAPage() {
        assertEquals(2, target(2, 2.34f, 200f))
        assertEquals(3, target(2, 2.36f, 200f))
        assertEquals(2, target(2, 1.66f, -200f))
        assertEquals(1, target(2, 1.64f, -200f))
    }

    @Test
    fun aSlowReleaseAfterAWholePageStaysOnTheNextPage() {
        assertEquals(3, target(2, 2.95f, 340f))
    }

    @Test
    fun aFastFlickTurnsOnePageWhateverTheDistance() {
        assertEquals(3, target(2, 2.05f, 2000f))
        assertEquals(1, target(2, 1.95f, -2000f))
    }

    @Test
    fun aFlickBackAfterADragForwardReturnsToTheStartPage() {
        assertEquals(2, target(2, 2.3f, -2000f))
    }

    @Test
    fun theTargetStaysInsideTheList() {
        assertEquals(4, target(4, 4.3f, 2000f))
        assertEquals(0, target(0, -0.3f, -2000f))
    }
}
