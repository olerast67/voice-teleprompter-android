package com.olerast.suflyor

import com.olerast.suflyor.overlay.manualScrollPosition
import com.olerast.suflyor.overlay.wheelDeltaPx
import org.junit.Assert.assertEquals
import org.junit.Test

class PrompterScrollTest {
    private fun scroll(axis: Float, mirrorY: Boolean = false, lastLineTop: Int = 200) =
        manualScrollPosition(80f, wheelDeltaPx(axis, 48f, mirrorY), lastLineTop)

    @Test fun wheelUsesTheSystemFactorAndPreservesFractionalSteps() {
        assertEquals(32f, scroll(1f), 0f)
        assertEquals(128f, scroll(-1f), 0f)
        assertEquals(92f, scroll(-0.25f), 0f)
    }

    @Test fun verticalMirrorReversesWheelDirection() {
        assertEquals(128f, scroll(1f, mirrorY = true), 0f)
        assertEquals(32f, scroll(-1f, mirrorY = true), 0f)
    }

    @Test fun cannotScrollPastFirstOrLastLine() {
        assertEquals(0f, scroll(100f), 0f)
        assertEquals(200f, scroll(-100f), 0f)
        assertEquals(0f, manualScrollPosition(0f, 48f, 0), 0f)
    }

    @Test fun horizontalOrInvalidInputDoesNotMoveText() {
        for (axis in listOf(0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertEquals(80f, scroll(axis), 0f)
        }
    }
}
