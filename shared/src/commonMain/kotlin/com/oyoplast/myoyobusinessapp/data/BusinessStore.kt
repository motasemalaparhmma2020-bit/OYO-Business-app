package com.oyoplast.myoyobusinessapp.data

/** One versioned business snapshot. Implementations must not overwrite on a failed comparison. */
interface BusinessStore {
    fun load(): String?
    fun compareAndSet(expected: String?, next: String): Boolean
}

/** Android supplies its SQLite store explicitly; browsers use a local adapter. */
expect fun platformBusinessStore(): BusinessStore?

expect fun platformPersonalStore(): BusinessStore?
