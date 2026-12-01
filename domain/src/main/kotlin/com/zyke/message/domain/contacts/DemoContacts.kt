package com.zyke.message.domain.contacts

/**
 * The made-up people Demo mode shows. None is real: the numbers are in the reserved fictional range and the Contacts page says
 * "Demo" at the top. Nothing is read from or written to the phone.
 */
object DemoContacts {
    private fun person(id: Long, given: String, family: String, number: String, star: Boolean = false, org: String? = null) = Contact(
        id = id, lookupKey = "demo$id", displayName = "$given $family", givenName = given, familyName = family,
        phones = listOf(ContactPhone(number, PhoneKind.MOBILE, primary = true)),
        emails = listOf(ContactEmail("${given.lowercase()}@example.com", EmailKind.HOME)),
        organization = org, starred = star, accounts = listOf(ContactAccount("demo@example.com", ContactAccount.GOOGLE_TYPE))
    )

    fun sample(): List<Contact> = listOf(
        person(1, "Asha", "Rao", "+91 98765 00001", star = true),
        person(2, "Bilal", "Khan", "+91 98765 00002", org = "Demo Traders"),
        person(3, "Chitra", "Menon", "+91 98765 00003", star = true),
        person(4, "Dev", "Patel", "+91 98765 00004"),
        person(5, "Esha", "Nair", "+91 98765 00005", org = "Demo Labs"),
        person(6, "Farhan", "Sheikh", "+91 98765 00006"),
        person(7, "Gita", "Iyer", "+91 98765 00007")
    )

    fun repository(): ContactsRepository = InMemoryContactsRepository(
        sample(), listOf(ContactGroup(1, "Family", ContactAccount("demo@example.com", ContactAccount.GOOGLE_TYPE), 2)),
        listOf(ContactAccount("demo@example.com", ContactAccount.GOOGLE_TYPE), ContactAccount.DEVICE)
    )
}
