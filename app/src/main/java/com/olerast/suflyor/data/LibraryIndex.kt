package com.olerast.suflyor.data

/**
 * The library list kept in memory: a save changes one entry instead of listing the folder and parsing every
 * script again, which grew with the library and ran on the main thread. Order matches a fresh load: newest first.
 */
internal object LibraryIndex {
    /** [entry] in place of the one with the same id, or added when there is none. */
    fun <T> put(list: List<T>, entry: T, id: (T) -> String, updatedAt: (T) -> Long): List<T> =
        (list.filterNot { id(it) == id(entry) } + entry).sortedByDescending(updatedAt)

    fun <T> remove(list: List<T>, removedId: String, id: (T) -> String): List<T> = list.filterNot { id(it) == removedId }
}
