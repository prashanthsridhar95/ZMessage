package com.zyke.message.data.contacts

import android.content.Context
import android.net.Uri
import com.zyke.message.domain.contacts.ContactFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Reads and writes the `.vcf` file the person chose in the system file picker (a `content://` address it handed to this app). No storage permission. */
class ContactFilesAdapter(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) : ContactFiles {
    private val resolver = (context.applicationContext ?: context).contentResolver

    override suspend fun readText(location: String): String? = withContext(io) {
        try {
            resolver.openInputStream(Uri.parse(location))?.use { stream ->
                val bytes = stream.readBytes()
                bytes.copyOf(minOf(bytes.size, MAX_BYTES)).toString(Charsets.UTF_8)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    override suspend fun writeText(location: String, text: String): Boolean = withContext(io) {
        try {
            resolver.openOutputStream(Uri.parse(location), "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}
