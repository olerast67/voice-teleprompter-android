package com.olerast.suflyor

import com.olerast.suflyor.data.LibraryIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryIndexTest {
    private data class Entry(val id: String, val title: String, val updatedAt: Long)

    private fun put(list: List<Entry>, e: Entry) = LibraryIndex.put(list, e, Entry::id, Entry::updatedAt)

    @Test
    fun addedScriptGoesToTheTop() {
        val list = listOf(Entry("a", "A", 20), Entry("b", "B", 10))
        assertEquals(listOf("c", "a", "b"), put(list, Entry("c", "C", 30)).map { it.id })
    }

    @Test
    fun updatedScriptReplacesItsEntryAndMovesUp() {
        val list = listOf(Entry("a", "A", 20), Entry("b", "B", 10))
        val after = put(list, Entry("b", "B edited", 30))
        assertEquals(listOf("b", "a"), after.map { it.id })
        assertEquals("B edited", after.first().title)
    }

    @Test
    fun deletedScriptLeavesTheRestInOrder() {
        val list = listOf(Entry("a", "A", 30), Entry("b", "B", 20), Entry("c", "C", 10))
        assertEquals(listOf("a", "c"), LibraryIndex.remove(list, "b", Entry::id).map { it.id })
    }

    @Test
    fun removingAnUnknownIdChangesNothing() {
        val list = listOf(Entry("a", "A", 30))
        assertEquals(list, LibraryIndex.remove(list, "x", Entry::id))
    }
}
