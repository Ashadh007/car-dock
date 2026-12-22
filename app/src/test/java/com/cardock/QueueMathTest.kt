package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueMathTest {

    @Test
    fun findsFollowingItem() {
        assertEquals(2, QueueMath.indexOfNext(listOf(10L, 11L, 12L), 11L))
        assertEquals(1, QueueMath.indexOfNext(listOf(10L, 11L, 12L), 10L))
    }

    @Test
    fun lastItemHasNoSuccessor() {
        assertNull(QueueMath.indexOfNext(listOf(10L, 11L), 11L))
    }

    @Test
    fun unknownActiveIdHasNoSuccessor() {
        assertNull(QueueMath.indexOfNext(listOf(10L, 11L), 99L))
        assertNull(QueueMath.indexOfNext(emptyList(), 10L))
    }
}
