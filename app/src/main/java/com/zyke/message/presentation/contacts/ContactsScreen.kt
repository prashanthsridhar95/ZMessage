package com.zyke.message.presentation.contacts

import com.zyke.message.domain.suite.ContactRef
import com.zyke.message.domain.suite.SuiteLink

/**
 * A page above the contacts home. [uid] is unique per push, so a screen opened twice never shares a view model with its earlier self.
 * [encode] and [decode] let the stack survive a rotation or the process being recreated.
 */
sealed interface ContactsScreen {
    val uid: Int

    data class Detail(override val uid: Int, val ref: ContactRef) : ContactsScreen
    data class Editor(override val uid: Int, val id: Long?, val number: String? = null, val name: String? = null) : ContactsScreen
    data class Duplicates(override val uid: Int) : ContactsScreen
    data class Prefs(override val uid: Int) : ContactsScreen

    fun encode(): String = when (this) {
        is Detail -> when (ref) {
            is ContactRef.Id -> "detail|$uid|id|${ref.value}"
            is ContactRef.LookupKey -> "detail|$uid|key|${ref.value}"
        }
        is Editor -> "editor|$uid|${id ?: ""}|${number.orEmpty()}|${name.orEmpty()}"
        is Duplicates -> "dups|$uid"
        is Prefs -> "prefs|$uid"
    }

    companion object {
        fun decode(text: String): ContactsScreen? {
            val parts = text.split('|')
            val uid = parts.getOrNull(1)?.toIntOrNull() ?: return null
            return when (parts[0]) {
                "detail" -> detail(uid, parts)
                "editor" -> editor(uid, parts)
                "dups" -> Duplicates(uid)
                "prefs" -> Prefs(uid)
                else -> null
            }
        }

        private fun editor(uid: Int, parts: List<String>): ContactsScreen =
            Editor(uid, parts.getOrNull(2)?.toLongOrNull(), parts.getOrNull(3)?.ifEmpty { null }, parts.getOrNull(4)?.ifEmpty { null })

        private fun detail(uid: Int, parts: List<String>): ContactsScreen? {
            val value = parts.getOrNull(3) ?: return null
            return when (parts.getOrNull(2)) {
                "id" -> value.toLongOrNull()?.let { Detail(uid, ContactRef.Id(it)) }
                "key" -> Detail(uid, ContactRef.LookupKey(value))
                else -> null
            }
        }

        /** The page a link opens, or null for a link this app does not show (it opens the home). */
        fun forLink(uid: Int, link: SuiteLink?): ContactsScreen? = when (link) {
            is SuiteLink.Contact -> Detail(uid, link.ref)
            is SuiteLink.NewContact -> Editor(uid, null, link.number, link.name)
            else -> null
        }
    }
}
