package com.terust.app

object Native {
    init {
        System.loadLibrary("terust")
    }

    external fun start(shell: String, home: String, cols: Int, rows: Int): Long
    external fun write(handle: Long, data: ByteArray)
    external fun resize(handle: Long, cols: Int, rows: Int)
    external fun snapshot(handle: Long, offset: Int, force: Boolean): IntArray?
    external fun isClosed(handle: Long): Boolean
    external fun stop(handle: Long)
    external fun text(handle: Long): String?
    external fun event(handle: Long): String?
}
