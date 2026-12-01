package com.zyke.message.domain.contacts

/**
 * The made-up people Demo mode shows. None is real: the numbers are in the reserved fictional range and the Contacts page says
 * "Demo" at the top. Nothing is read from or written to the phone.
 */
object DemoContacts {
    private class Row(val given: String, val family: String, val starred: Boolean = false, val organization: String? = null)

    private val rows = listOf(
        Row("Asha", "Rao", starred = true), Row("Bilal", "Khan", organization = "Demo Traders"), Row("Chitra", "Menon", starred = true),
        Row("Dev", "Patel"), Row("Esha", "Nair", organization = "Demo Labs"), Row("Farhan", "Sheikh"), Row("Gita", "Iyer")
    )

    private val account = ContactAccount("demo@example.com", ContactAccount.GOOGLE_TYPE)

    fun sample(): List<Contact> = rows.mapIndexed { index, row ->
        val id = index + 1L
        Contact(
            id = id, lookupKey = "demo$id", displayName = "${row.given} ${row.family}", givenName = row.given, familyName = row.family,
            phones = listOf(ContactPhone("+91 98765 %05d".format(id), PhoneKind.MOBILE, primary = true)),
            emails = listOf(ContactEmail("${row.given.lowercase()}@example.com", EmailKind.HOME)),
            organization = row.organization, starred = row.starred, accounts = listOf(account)
        )
    }

    fun repository(): ContactsRepository =
        InMemoryContactsRepository(sample(), listOf(ContactGroup(1, "Family", account, 2)), listOf(account, ContactAccount.DEVICE))
}
