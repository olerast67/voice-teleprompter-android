package com.olerast.suflyor

import com.olerast.suflyor.data.ShootQueue
import org.junit.Assert.*
import org.junit.Test

class ShootQueueTest {
    @Test fun selectingAndRemovingDoesNotResetFilmedScripts() {
        val marks = setOf("old")
        val first = ShootQueue(listOf("new"), marks)
        val selected = ShootQueue(first.toggle("old"), marks)
        assertEquals(1, selected.done)
        assertEquals("new", selected.next)
        assertEquals(first.order, selected.toggle("old"))
        assertTrue(ShootQueue(listOf("old"), marks).complete)
    }

    @Test fun progress() {
        val queue = ShootQueue(listOf("a", "b", "a", "c"), setOf("a", "x"))
        assertEquals(1, queue.done)
        assertEquals("b", queue.next)
        assertEquals("c", queue.promote("c").first())
        assertFalse(queue.complete)
        assertTrue(ShootQueue(queue.order, queue.order.toSet()).complete)
        assertFalse(ShootQueue(emptyList(), emptySet()).complete)
    }
}
