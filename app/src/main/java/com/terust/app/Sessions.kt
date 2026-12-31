package com.terust.app

object Sessions {
    private const val LIMIT = 6
    private val handles = mutableListOf<Long>()
    var index = 0
        private set

    val count get() = handles.size
    val current get() = handles.getOrElse(index) { 0L }

    fun create(home: String, cols: Int, rows: Int): Boolean {
        if (handles.size >= LIMIT) return false
        val handle = Native.start("/system/bin/sh", home, cols, rows)
        if (handle == 0L) return false
        handles.add(handle)
        index = handles.lastIndex
        return true
    }

    fun select(position: Int) {
        if (position in handles.indices) index = position
    }

    fun closeCurrent() {
        if (index !in handles.indices) return
        Native.stop(handles.removeAt(index))
        index = index.coerceAtMost(handles.lastIndex).coerceAtLeast(0)
    }

    fun closeAll() {
        handles.forEach(Native::stop)
        handles.clear()
        index = 0
    }
}
