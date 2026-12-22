package com.cardock

object QueueMath {

    /** Index of the item after [activeId], or null when it is last or not in [ids]. */
    fun indexOfNext(ids: List<Long>, activeId: Long): Int? {
        val index = ids.indexOf(activeId)
        if (index == -1 || index == ids.lastIndex) return null
        return index + 1
    }
}
