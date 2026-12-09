package com.floatingfriends.service

/** Tiny observable flag so screens can reflect the overlay state without binders. */
object ServiceState {
    @Volatile
    var running: Boolean = false
        internal set

    @Volatile
    var lastError: String? = null
        internal set
}
