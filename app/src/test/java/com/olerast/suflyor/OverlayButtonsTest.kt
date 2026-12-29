package com.olerast.suflyor

import com.olerast.suflyor.overlay.OverlayButtons
import com.olerast.suflyor.overlay.overlayButtons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayButtonsTest {
    @Test fun phoneWidthsKeepTheStatusAndCloseButton() {
        for (width in listOf(320, 360, 393, 407)) {
            assertEquals(OverlayButtons(true, 144), overlayButtons(width - 8, 48, 64))
        }
        assertEquals(OverlayButtons(false, 288), overlayButtons(408 - 8, 48, 64))
    }

    @Test fun sidePanelsReserveFixedButtonsAndAtLeastOneScrollableTarget() {
        for (target in listOf(48, 72, 126, 144)) {
            val status = target * 4 / 3
            for (width in 2 * target..12 * target) {
                val layout = overlayButtons(width, target, status)
                val fixed = if (layout.compact) 2 * target else target
                assertTrue(layout.stripWidth >= target)
                assertTrue(layout.stripWidth + fixed <= width)
                if (width >= 2 * target + status) assertTrue(width - layout.stripWidth - fixed >= status / 2)
                if (width >= 5 * target + status) assertTrue(width - layout.stripWidth - fixed >= status)
            }
        }
    }
}
