package com.olerast.suflyor.overlay

internal data class OverlayButtons(val compact: Boolean, val stripWidth: Int)

/** Widths in pixels, excluding outer padding. Close stays fixed on both pages. */
internal fun overlayButtons(available: Int, target: Int, status: Int): OverlayButtons {
    if (available >= 7 * target + status) return OverlayButtons(false, 6 * target)
    // In the smallest side windows the menu itself would crowd out playback.
    // Scroll all six actions instead, with Close still outside the scroll view.
    if (available < 3 * target + status) {
        val room = (available - target).coerceAtLeast(0)
        return OverlayButtons(false, (room - status).coerceAtLeast(target).coerceAtMost(room))
    }
    // Reserve Back/More and Close. Prefer three complete controls over a partially visible third.
    val room = available - 2 * target
    val strip = when {
        room >= 3 * target + status / 2 -> 3 * target
        else -> room - status
    }
    return OverlayButtons(true, strip)
}
