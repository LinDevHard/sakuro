package com.rinwave.sakuro.feature.player.gestures

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class SeekSwipeSessionTest {

    private fun session(startMs: Long = 60_000, durationMs: Long = 600_000, widthPx: Float = 1000f) =
        SeekSwipeSession(startMs, durationMs, widthPx)

    @Test
    fun `a full-width swipe seeks one full window forward`() {
        assertEquals(60_000 + SeekSwipeSession.FULL_WIDTH_SEEK_MS, session().positionFor(1000f))
    }

    @Test
    fun `a leftward swipe rewinds proportionally`() {
        assertEquals(60_000 - SeekSwipeSession.FULL_WIDTH_SEEK_MS / 2, session().positionFor(-500f))
    }

    @Test
    fun `no displacement keeps the position`() {
        assertEquals(60_000, session().positionFor(0f))
    }

    @Test
    fun `seeking below zero clamps to zero`() {
        assertEquals(0, session(startMs = 5_000).positionFor(-1000f))
    }

    @Test
    fun `seeking past the end clamps to the duration`() {
        assertEquals(600_000, session(startMs = 590_000).positionFor(1000f))
    }

    @Test
    fun `with unknown duration the seek is unbounded`() {
        assertEquals(60_000 + SeekSwipeSession.FULL_WIDTH_SEEK_MS, session(durationMs = 0).positionFor(1000f))
    }

    @Test
    fun `sensitivity scales the seek distance`() {
        val half = SeekSwipeSession(60_000, 600_000, 1000f, sensitivity = 0.5f)
        assertEquals(60_000 + SeekSwipeSession.FULL_WIDTH_SEEK_MS / 2, half.positionFor(1000f))

        val double = SeekSwipeSession(60_000, 600_000, 1000f, sensitivity = 2f)
        assertEquals(60_000 + SeekSwipeSession.FULL_WIDTH_SEEK_MS * 2, double.positionFor(1000f))
    }
}

class LevelSwipeSessionTest {

    @Test
    fun `swiping up raises the level`() {
        assertEquals(0.75f, LevelSwipeSession(0.5f, 1000f).levelFor(-250f))
    }

    @Test
    fun `swiping down lowers the level`() {
        assertEquals(0.25f, LevelSwipeSession(0.5f, 1000f).levelFor(250f))
    }

    @Test
    fun `the level is clamped to 0-1`() {
        assertEquals(1f, LevelSwipeSession(0.9f, 1000f).levelFor(-500f))
        assertEquals(0f, LevelSwipeSession(0.1f, 1000f).levelFor(500f))
    }

    @Test
    fun `sensitivity scales the level change`() {
        assertEquals(0.625f, LevelSwipeSession(0.5f, 1000f, sensitivity = 0.5f).levelFor(-250f))
        assertEquals(1f, LevelSwipeSession(0.5f, 1000f, sensitivity = 2f).levelFor(-250f))
    }
}

class VideoZoomTest {
    private val viewport = IntSize(400, 400)
    private val center = Offset(200f, 200f)

    @Test
    fun keepsFocusWhileMovingAndScaling() {
        val zoom = VideoZoom().transform(viewport, viewport, Offset(100f, 250f), Offset(20f, 10f), 2f)
        assertEquals(VideoZoom(2f, Offset(120f, -40f)), zoom)
        assertEquals(VideoZoom(), zoom.transform(viewport, viewport, center, Offset.Zero, 0.4f))
    }

    @Test
    fun clampsPanToVideoEdgesAndCentersLetterboxedAxis() {
        val video = IntSize(800, 400)
        val drag = Offset(-900f, 900f)
        val zoom = VideoZoom().transform(viewport, video, center, drag, 1.25f)
        assertEquals(VideoZoom(1.25f, Offset(-50f, 0f)), zoom)
        assertEquals(VideoZoom(4f, Offset(-600f, 200f)), zoom.transform(viewport, video, center, drag, 10f))
        assertEquals(Offset.Zero, zoom.transform(viewport, video, center, Offset(50f, 0f), zoom.scale).offset)
    }

    @Test
    fun snapsOnlyNearReachableFitAndFill() {
        val fill = fillScale(viewport, IntSize(200, 400))
        assertEquals(2f, fill)
        assertEquals(2f, snapScale(1.94f, fill))
        assertEquals(1f, snapScale(1.04f, fill))
        assertEquals(1.8f, snapScale(1.8f, fill))
        assertEquals(4f, snapScale(4.05f, 4.1f))
    }

    @Test
    fun overdragIsBoundedAndReleaseReturnsToEdge() {
        val zoom = VideoZoom(2f).transform(viewport, viewport, center, Offset(999f, 0f), 2f, elastic = true)
        kotlin.test.assertTrue(zoom.offset.x in 201f..214f)
        val edge = zoom.transform(viewport, viewport, center, Offset.Zero, zoom.scale)
        assertEquals(VideoZoom(2f, Offset(200f, 0f)), edge)
    }
}

class PinchScaleTest {
    @Test
    fun firstPinchStopsAtFillAndNextPinchZoomsFreely() {
        val first = PinchScale(1f, 2f)
        assertEquals(2f, first.update(1.25f))
        assertEquals(2f, first.update(1.1f))
        assertEquals(2.5f, PinchScale(2f, 2f).update(1.25f))
    }

    @Test
    fun continuousPinchCanPassThroughFillInBothDirections() {
        val pinch = PinchScale(1f, 2f)
        assertEquals(2.5f, pinch.update(1.875f))
        assertEquals(2f, pinch.update(0.75f))
        assertEquals(1f, pinch.release(pinch.update(0.75f)))
    }

    @Test
    fun reversePinchStopsAtFillAndNextPinchReturnsToFit() {
        val pinch = PinchScale(3f, 2f)
        assertEquals(2f, pinch.update(0.6f))
        val reverse = PinchScale(2f, 2f)
        assertEquals(1f, reverse.release(reverse.update(0.9f)))
    }

    @Test
    fun smallMovementDoesNotCommitAndPanningPreservesScale() {
        val pinch = PinchScale(1f, 3.9f)
        assertEquals(1f, pinch.release(pinch.update(1.04f)))
        assertEquals(3.9f, pinch.release(pinch.update(1.1f)))
        assertEquals(2f, PinchScale(2f, 2f).update(1f))
    }

    @Test
    fun grabbingTheSpringPreservesTheCurrentScale() {
        val pinch = PinchScale(1.3f, 2f)
        assertEquals(1.3f, pinch.update(1f))
        kotlin.test.assertTrue(pinch.update(1.001f) in 1.3f..1.32f)
    }

    @Test
    fun skipsStopWhenAlreadyFilledOrUnreachable() {
        assertEquals(1.3f, PinchScale(1f, 1f).update(1.3f))
        assertEquals(1.3f, PinchScale(1f, 5f).update(1.3f))
    }
}
