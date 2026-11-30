package com.zyke.message.domain.conversation

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.nickname.CategoryChoice
import com.zyke.message.domain.nickname.NicknameProfiles

/**
 * Sender alias groups: senders the person gave the same name AND the same category are one sender to them, so the sender-wise
 * inbox shows them as one row, they share one picture, and "More from Airtel" lists all of them. India's DLT headers differ by
 * route and category ("AIRTEL-S", "VM-AIRTEL-S", "AX-AIRTELP-T", "Airtel"), so the app cannot know they are one company; the person says
 * so once, with a name and a category, and nothing else is asked.
 *
 * **The rule.** A sender is in a group when the person named it (a name for the sender, not for one payment or a payee) and filed it
 * under a category (their choice, not the app's guess). Two senders are one group when [nameKey] of the names is equal and the
 * categories are equal. The same name with different categories, or with none chosen, never merges ("Airtel" as Network Carrier and
 * "Airtel" as Bills stay two rows). The group key is `<nameKey>|<category>`.
 *
 * **The name is compared as everywhere else**: [NicknameProfiles.normalise] (case, spacing and punctuation do not matter: "airtel",
 * "AIRTEL " and "Airtel!" are one name; "Air-tel" is "air tel", a different name; nothing is fuzzy).
 *
 * **Derived, never stored.** The group is read off what the pipeline already put on each message (the nickname stage's
 * `Merchant.renamed` / `originalName` / `nicknameOwn` and the category stage's `categoryOverridden` / `categoryOwn` /
 * `customCategoryId`). Changing or clearing a name or a category therefore moves a sender in or out of its group the moment the
 * message list changes, through the same instant path as the name and the category themselves, and nothing is saved that could be
 * left behind. Mutes, pins, archives, reads, rules and the counting of payments stay keyed by what they were (raw sender, message id);
 * a group is a presentation of the senders and changes none of them.
 */
object SenderGroups {

    /** The prefix of a conversation key that stands for a group rather than one raw sender (a [SenderKey] is upper case, so this never collides). */
    const val KEY_PREFIX = "group:"

    /** A group's key as a conversation key. */
    fun conversationKey(groupKey: String): String = KEY_PREFIX + groupKey

    /** The group key a conversation key stands for, or null when it is a plain sender key. */
    fun groupKeyOf(conversationKey: String): String? =
        if (conversationKey.startsWith(KEY_PREFIX)) conversationKey.substring(KEY_PREFIX.length) else null

    /** A name as it is compared: see [NicknameProfiles.normalise]. */
    fun nameKey(name: String): String = NicknameProfiles.normalise(name)

    /** True when what the person chose for [message] is on the sender itself, not on a payee the message names. */
    private fun isSenderLevel(message: ClassifiedMessage): Boolean =
        CategoryKey.of(message) == CategoryKey.normalise(message.message.sender)

    /**
     * The group [message] says its sender belongs to, or null. Only a message that carries the sender's own name (not a name for one
     * payment, not a payee's) and the sender's own category choice (not one for one payment, not the app's guess) speaks for the
     * sender. Cheap checks first: the name is normalised only for a message that passed them.
     */
    fun keyOf(message: ClassifiedMessage): String? {
        val merchant = message.merchant
        // originalName is set only while the pipeline's nickname stage has applied a nickname, which is what a hand-made entry never has.
        if (!merchant.renamed || merchant.originalName == null || message.nicknameOwn) return null
        if (!message.categoryOverridden || message.categoryOwn) return null
        if (!isSenderLevel(message)) return null
        val name = nameKey(merchant.name)
        if (name.isEmpty()) return null
        return name + "|" + (message.customCategoryId ?: message.category.name)
    }

    /** One raw sender (by [SenderKey]) of a group. */
    data class Member(
        val senderKey: String,
        /** Every raw header it has sent from, as they came ("VM-AIRTEL-S", "Airtel"), newest first. */
        val headers: List<String>,
        val messages: Int,
        val newest: Long
    )

    /** Two or more senders that are one to the person. [members] are newest first. */
    data class Group(val key: String, val name: String, val members: List<Member>) {
        val conversationKey: String get() = conversationKey(key)
    }

    /** Every group of an inbox, found in one pass; a sender that is alone with its name and category is not in one. */
    class Index internal constructor(private val bySender: Map<String, Group>, private val byKey: Map<String, Group>) {
        val isEmpty: Boolean get() = byKey.isEmpty()
        val groups: Collection<Group> get() = byKey.values
        fun ofSender(senderKey: String): Group? = bySender[senderKey]
        fun ofKey(groupKey: String): Group? = byKey[groupKey]
    }

    private class Acc(var newest: Long) {
        val headers = LinkedHashSet<String>()
        var messages = 0
        var groupKey: String? = null
        var keyDate = Long.MIN_VALUE
        var name = ""
    }

    /**
     * The groups of [messages] (any order, archived ones included), in one pass over them. A sender whose messages speak for two
     * different groups (two headers under one [SenderKey] named differently) belongs to the one its newest speaking message says.
     */
    fun index(messages: List<ClassifiedMessage>): Index {
        val senders = HashMap<String, Acc>()
        val keys = HashMap<String, String>()
        for (m in messages) {
            val raw = m.message.sender
            val sender = keys.getOrPut(raw) { SenderKey.of(raw) }
            val date = m.message.date
            val acc = senders.getOrPut(sender) { Acc(date) }
            acc.messages++
            acc.headers += raw
            if (date > acc.newest) acc.newest = date
            // Newest-first input: after the first speaking message every older one is skipped before any work.
            if (date > acc.keyDate) {
                val key = keyOf(m)
                if (key != null) {
                    acc.groupKey = key
                    acc.keyDate = date
                    acc.name = m.merchant.name
                }
            }
        }
        val grouped = HashMap<String, ArrayList<Map.Entry<String, Acc>>>()
        for (entry in senders.entries) {
            val key = entry.value.groupKey ?: continue
            grouped.getOrPut(key) { ArrayList() }.add(entry)
        }
        val bySender = HashMap<String, Group>()
        val byKey = HashMap<String, Group>()
        for ((key, entries) in grouped) {
            if (entries.size < 2) continue
            val members = entries.map { (sender, acc) -> Member(sender, acc.headers.toList(), acc.messages, acc.newest) }
                .sortedWith(compareByDescending<Member> { it.newest }.thenBy { it.senderKey })
            val name = entries.maxWith(compareBy<Map.Entry<String, Acc>> { it.value.keyDate }.thenBy { it.key }).value.name
            val group = Group(key, name, members)
            byKey[key] = group
            for (member in members) bySender[member.senderKey] = group
        }
        return Index(bySender, byKey)
    }

    /**
     * One picture for a group. Each sender-level message of a group member carries the picture the person chose for its own sender
     * (`Merchant.imageKey`, set by the images stage). For a group the picture is:
     *
     * 1. a picture chosen for one payment (`msg:`) always stays on that payment;
     * 2. else the **most recently chosen** picture among the members ([chosenAt], from the image store), so choosing a picture on
     *    one member applies to all of them, and removing it shows the next most recent one; ties go to the member with more
     *    messages, then to the smaller key, so the pick never flips between runs;
     * 3. else nothing here: the brand logo found by the shared name (the logo list or the website icon), then the generic one, exactly as
     *    for a single sender.
     *
     * Nothing is copied or deleted: members without their own picture point at the chosen one's key, so a picture exists once, and
     * pictures chosen per sender before grouping (no migration needed) are simply candidates. This runs after the nickname stage,
     * because that is when the names and categories that make a group are on the messages.
     *
     * @return the same list when no group has a picture to share; unchanged messages stay the same instances
     */
    fun shareImages(messages: List<ClassifiedMessage>, chosenAt: Map<String, Long>): List<ClassifiedMessage> {
        val index = index(messages)
        if (index.isEmpty) return messages
        val keys = HashMap<String, String>()
        fun senderOf(m: ClassifiedMessage): String = keys.getOrPut(m.message.sender) { SenderKey.of(m.message.sender) }

        // How many messages carry each candidate picture, per group.
        val tally = HashMap<String, HashMap<String, Int>>()
        for (m in messages) {
            val image = m.merchant.imageKey ?: continue
            if (image != CategoryKey.of(m)) continue
            val group = index.ofSender(senderOf(m)) ?: continue
            if (!isSenderLevel(m)) continue
            val counts = tally.getOrPut(group.key) { HashMap() }
            counts[image] = (counts[image] ?: 0) + 1
        }
        if (tally.isEmpty()) return messages
        val picks = HashMap<String, String>()
        for ((group, counts) in tally) {
            val best = counts.entries.maxWith(
                compareBy<Map.Entry<String, Int>> { chosenAt[it.key] ?: 0L }.thenBy { it.value }.thenByDescending { it.key }
            )
            picks[group] = best.key
        }

        var out: ArrayList<ClassifiedMessage>? = null
        for (i in messages.indices) {
            val m = messages[i]
            val group = index.ofSender(senderOf(m)) ?: continue
            val pick = picks[group.key] ?: continue
            if (!isSenderLevel(m)) continue
            val image = m.merchant.imageKey
            if (image == pick || (image != null && image.startsWith(MESSAGE_PREFIX))) continue
            (out ?: ArrayList(messages).also { out = it })[i] = m.copy(merchant = m.merchant.copy(imageKey = pick))
        }
        return out ?: messages
    }

    private const val MESSAGE_PREFIX = "msg:"

    /** What setting [nickname] and [category] on a sender did to its group: how many other senders it now shares them with. */
    data class Joined(val name: String, val otherSenders: Int)

    /**
     * After a naming edit, "Grouped with 2 other senders under Airtel": the senders (other than those named now) that already carry
     * [nickname] with the same [category] choice as a sender-level choice. [messages] are the inbox as it was before the edit,
     * [targetKeys] the store keys just named (sender keys as [CategoryKey.of] makes them), [nicknames] and [chosen] the stores as they
     * were. Null when nobody else shares both, so nothing is shown. A name carried by others in another category, or with none, is not a join.
     */
    fun joined(
        nickname: String,
        category: CategoryChoice,
        targetKeys: Set<String>,
        messages: List<ClassifiedMessage>,
        nicknames: Map<String, String>,
        chosen: (String) -> CategoryChoice
    ): Joined? {
        val wanted = nameKey(nickname)
        if (wanted.isEmpty() || category.isEmpty) return null
        // The few stored names that match first; only those are asked for their category.
        val sharing = nicknames.entries
            .filter { it.key !in targetKeys && !it.key.startsWith(MESSAGE_PREFIX) && nameKey(it.value) == wanted }
            .map { it.key }.filterTo(HashSet()) { chosen(it) == category }
        if (sharing.isEmpty()) return null
        val keys = HashMap<String, String>()
        val others = HashSet<String>()
        val own = HashSet<String>()
        for (m in messages) {
            if (!isSenderLevel(m)) continue
            val key = CategoryKey.of(m)
            val bucket = when {
                key in targetKeys -> own
                key in sharing -> others
                else -> continue
            }
            bucket += keys.getOrPut(m.message.sender) { SenderKey.of(m.message.sender) }
        }
        others.removeAll(own)
        return if (own.isEmpty() || others.isEmpty()) null else Joined(nickname.trim(), others.size)
    }

    /** The raw headers of the other senders in [sender]'s group, for the editor's "Also used by" line; empty when it has none. */
    fun alsoUsedBy(index: Index, sender: String): List<String> {
        val senderKey = SenderKey.of(sender)
        val group = index.ofSender(senderKey) ?: return emptyList()
        return group.members.filter { it.senderKey != senderKey }.flatMap { it.headers }
    }
}
