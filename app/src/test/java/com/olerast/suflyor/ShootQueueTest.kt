package com.olerast.suflyor

import com.olerast.suflyor.data.ShootQueue
import org.junit.Assert.*
import org.junit.Test

class ShootQueueTest {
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
