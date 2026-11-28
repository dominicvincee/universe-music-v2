package com.universe.music

import com.universe.music.player.queueInsertIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueOrderTest {
    private data class Item(val name: String, val queued: Boolean = false)

    private fun MutableList<Item>.enqueue(current: Int, name: String) =
        add(queueInsertIndex(current, map { it.queued }), Item(name, true))

    @Test
    fun queuedSongsPlayBeforeRestOfList_inOrderAdded() {
        val list = mutableListOf(Item("A"), Item("B"), Item("C"))
        list.enqueue(0, "X")
        list.enqueue(0, "Y")
        assertEquals(listOf("A", "X", "Y", "B", "C"), list.map { it.name })
        // Saat X sedang diputar, tambahan baru tetap di belakang Y.
        list.enqueue(1, "Z")
        assertEquals(listOf("A", "X", "Y", "Z", "B", "C"), list.map { it.name })
    }

    @Test
    fun appendsWhenCurrentIsLast() {
        assertEquals(1, queueInsertIndex(0, listOf(false)))
    }
}
