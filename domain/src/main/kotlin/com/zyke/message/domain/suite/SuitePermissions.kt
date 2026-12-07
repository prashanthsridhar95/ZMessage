package com.zyke.message.domain.suite

/**
 * Every runtime permission the three newer apps will ask for, and why. NONE of these is in the manifest yet: each feature adds the
 * ones it needs together with its code, its policy-test line and its entry in docs/PRIVACY.md (see `SuitePolicyTest`). [androidName] is
 * the `android.permission.*` constant's value; [group] is how Android shows them (one dialog per group).
 */
enum class SuitePermission(val androidName: String, val group: PermissionGroup, val reason: String) {
    READ_CONTACTS("android.permission.READ_CONTACTS", PermissionGroup.CONTACTS, "Show your contacts and the names behind numbers"),
    WRITE_CONTACTS("android.permission.WRITE_CONTACTS", PermissionGroup.CONTACTS, "Save and edit contacts, in the account you pick"),
    READ_CALENDAR("android.permission.READ_CALENDAR", PermissionGroup.CALENDAR, "Show the events of your calendars"),
    WRITE_CALENDAR("android.permission.WRITE_CALENDAR", PermissionGroup.CALENDAR, "Add and change events, in the calendar you pick"),
    CALL_PHONE("android.permission.CALL_PHONE", PermissionGroup.PHONE, "Place a call the moment you tap Call"),
    READ_CALL_LOG("android.permission.READ_CALL_LOG", PermissionGroup.CALL_LOG, "Show your recent calls"),
    WRITE_CALL_LOG("android.permission.WRITE_CALL_LOG", PermissionGroup.CALL_LOG, "Clear or delete entries of your recent calls"),
    READ_PHONE_STATE(
        "android.permission.READ_PHONE_STATE", PermissionGroup.PHONE, "See your SIMs, so you can pick which one places a call"
    );

    companion object {
        /** Permissions the suite deliberately does not use, with the reason: a person reading the list should see what is NOT asked. */
        val deliberatelyNotRequested: Map<String, String> = mapOf(
            "android.permission.GET_ACCOUNTS" to "account names come from the contact and calendar providers' own columns"
        )
    }
}

/** How Android groups permissions in its dialogs. */
enum class PermissionGroup { CONTACTS, CALENDAR, PHONE, CALL_LOG }

/** What the person has done about one permission. */
enum class PermissionState {
    GRANTED,

    /** Not granted; the system will still show its dialog. */
    DENIED,

    /** Refused with "don't ask again" (or twice): only the app's settings page can grant it. */
    PERMANENTLY_DENIED,

    /** This app does not use it. */
    NOT_NEEDED
}

/** Reads the state of a suite permission on the phone. Implemented by the feature that first asks (data or presentation adapter). */
fun interface SuitePermissionStates {
    fun state(permission: SuitePermission): PermissionState
}

/** Nothing is granted: previews and tests that do not care. */
object NoSuitePermissionStates : SuitePermissionStates {
    override fun state(permission: SuitePermission): PermissionState = PermissionState.DENIED
}

/** What each app needs, how far along it is, and the rules that turn the system's three answers into a [PermissionState]. */
object SuitePermissions {
    /** The permissions [app] needs to do its job fully, in the order it asks. */
    fun needed(app: SuiteApps): List<SuitePermission> = when (app) {
        SuiteApps.MESSAGES -> emptyList()
        SuiteApps.PHONE -> listOf(
            SuitePermission.CALL_PHONE, SuitePermission.READ_CALL_LOG, SuitePermission.WRITE_CALL_LOG, SuitePermission.READ_PHONE_STATE
        )
        SuiteApps.CONTACTS -> listOf(SuitePermission.READ_CONTACTS, SuitePermission.WRITE_CONTACTS)
        SuiteApps.CALENDAR -> listOf(SuitePermission.READ_CALENDAR, SuitePermission.WRITE_CALENDAR)
    }

    /** The permissions without which [app] shows nothing useful (what the explanation screen asks for first). */
    fun essential(app: SuiteApps): List<SuitePermission> = when (app) {
        SuiteApps.MESSAGES -> emptyList()
        SuiteApps.PHONE -> listOf(SuitePermission.READ_CALL_LOG)
        SuiteApps.CONTACTS -> listOf(SuitePermission.READ_CONTACTS)
        SuiteApps.CALENDAR -> listOf(SuitePermission.READ_CALENDAR)
    }

    /** Turns the system's answers into a state: [granted]; whether the person was [asked] before; whether the system would [showRationale] now. */
    fun resolve(granted: Boolean, asked: Boolean, showRationale: Boolean): PermissionState = when {
        granted -> PermissionState.GRANTED
        asked && !showRationale -> PermissionState.PERMANENTLY_DENIED
        else -> PermissionState.DENIED
    }

    /** The state of each of [app]'s permissions; empty for an app that needs none ([overall] then says NOT_NEEDED). */
    fun statesOf(app: SuiteApps, source: SuitePermissionStates): Map<SuitePermission, PermissionState> =
        needed(app).associateWith { source.state(it) }

    /** One state for the whole app, judged by its essential permissions: the worst of them (permanently denied, then denied, then granted). */
    fun overall(app: SuiteApps, states: Map<SuitePermission, PermissionState>): PermissionState {
        val essentials = essential(app)
        if (essentials.isEmpty()) return PermissionState.NOT_NEEDED
        val mine = essentials.map { states[it] ?: PermissionState.DENIED }
        return when {
            PermissionState.PERMANENTLY_DENIED in mine -> PermissionState.PERMANENTLY_DENIED
            PermissionState.DENIED in mine -> PermissionState.DENIED
            else -> PermissionState.GRANTED
        }
    }

    /** The permissions of [app] still to be granted, in asking order. */
    fun missing(app: SuiteApps, states: Map<SuitePermission, PermissionState>): List<SuitePermission> =
        needed(app).filter { (states[it] ?: PermissionState.DENIED) != PermissionState.GRANTED }

    /** The distinct permission groups, in order, [permissions] fall into (the system shows one dialog per group). */
    fun groups(permissions: List<SuitePermission>): List<PermissionGroup> = permissions.map { it.group }.distinct()
}

/** The words of the explanation screen an app shows before the system's permission dialog (first open of that app only). */
data class PermissionExplanation(val title: String, val body: String, val bullets: List<String>, val privacy: String)

/** The designed explanation text per app. Plain language, no jargon, and the same promise on every screen: it stays on the phone. */
object SuitePermissionCopy {
    const val PRIVACY_LINE = "Everything stays on this phone. Zyke sends nothing anywhere."
    const val GRANT_LABEL = "Continue"
    const val NOT_NOW_LABEL = "Not now"
    const val SETTINGS_LABEL = "Open settings"

    fun forApp(app: SuiteApps): PermissionExplanation? = when (app) {
        SuiteApps.MESSAGES -> null
        SuiteApps.PHONE -> PermissionExplanation(
            "Calls and recents",
            "Zyke Phone shows your recent calls and places a call when you tap Call.",
            listOf(
                "Call log: your recent calls and who they were with",
                "Contacts: the names and pictures behind the numbers",
                "Phone: place a call straight away instead of opening the dial pad"
            ),
            PRIVACY_LINE
        )
        SuiteApps.CONTACTS -> PermissionExplanation(
            "Your contacts",
            "Zyke Contacts shows the people already on your phone, Google included.",
            listOf(
                "Read: your contacts, groups and photos",
                "Write: save or change a contact, in the account you choose",
                "Call log: your recent calls with each person"
            ),
            PRIVACY_LINE
        )
        SuiteApps.CALENDAR -> PermissionExplanation(
            "Your calendars",
            "Zyke Calendar shows the events already on your phone, Google included.",
            listOf("Read: your events and reminders", "Write: add or change an event, in the calendar you choose"),
            PRIVACY_LINE
        )
    }
}
