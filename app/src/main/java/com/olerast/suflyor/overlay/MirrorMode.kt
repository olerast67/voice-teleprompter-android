package com.olerast.suflyor.overlay

import androidx.annotation.StringRes
import com.olerast.suflyor.R

/** How the prompter text is flipped for teleprompter glass. */
enum class MirrorMode(val x: Boolean, val y: Boolean, @param:StringRes val label: Int) {
    OFF(false, false, R.string.mirror_off),
    HORIZONTAL(true, false, R.string.mirror_horizontal),
    VERTICAL(false, true, R.string.mirror_vertical),
    BOTH(true, true, R.string.mirror_both),
    ;

    fun next(): MirrorMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromAxes(x: Boolean, y: Boolean): MirrorMode = entries.first { it.x == x && it.y == y }
    }
}
