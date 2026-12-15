package com.olerast.suflyor.data

internal class ShootQueue(ids: List<String>, filmed: Set<String>) {
    val order = ids.distinct()
    val remaining = order.filterNot { it in filmed }
    val done = order.size - remaining.size
    val complete = order.isNotEmpty() && remaining.isEmpty()
    val next = remaining.firstOrNull()
    fun toggle(id: String) = if (id in order) order - id else order + id
    fun promote(id: String) = if (id in remaining) listOf(id) + (order - id) else order
}
