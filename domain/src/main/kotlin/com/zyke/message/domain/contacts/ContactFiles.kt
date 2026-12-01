package com.zyke.message.domain.contacts

/**
 * Reads and writes a file the person picked in the system file picker, named by the address the picker gave ([location], an opaque string
 * to the domain). Implemented in `data/contacts`; no storage permission is involved because the picker grants access to that one file.
 */
interface ContactFiles {
    /** The text of the file, or null when it cannot be read. Large files are cut at a few megabytes. */
    suspend fun readText(location: String): String?

    /** Replaces the file's contents; false when it cannot be written. */
    suspend fun writeText(location: String, text: String): Boolean
}

object NoContactFiles : ContactFiles {
    override suspend fun readText(location: String): String? = null
    override suspend fun writeText(location: String, text: String): Boolean = false
}
