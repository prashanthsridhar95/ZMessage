package com.zyke.message.domain.suite

/** What happened to a request to open something. */
enum class SuiteOpenResult {
    /** One of the suite's own activities took it. */
    OPENED_IN_SUITE,

    /** The phone's own app (or WhatsApp) took it. */
    OPENED_ON_PHONE,

    /** Nothing could show it (no app, a refused intent, an invalid link). */
    UNAVAILABLE
}

/**
 * Opens a [SuiteLink] or a whole suite app. Implemented on the phone by `presentation/suite/SuiteLauncher` (explicit intents to the right
 * activity, or the system's own app when the owner is not ready) and installed by the `Application` as [AppSuiteNavigator]. Never starts
 * anything by itself: only a tap reaches it. Nothing in a link is logged.
 */
interface SuiteNavigator {
    fun open(link: SuiteLink): SuiteOpenResult

    /** Opens [app] on its home screen. A hidden icon does not matter; an app that is not ready is [SuiteOpenResult.UNAVAILABLE]. */
    fun openApp(app: SuiteApps): SuiteOpenResult

    /** Opens the phone's own "Accounts" settings, where a Google account is added. Returns whether a screen was opened. */
    fun openAccountSettings(): Boolean
}

/** Opens nothing: previews, tests, and a process that has not installed the navigator. */
object NoSuiteNavigator : SuiteNavigator {
    override fun open(link: SuiteLink): SuiteOpenResult = SuiteOpenResult.UNAVAILABLE
    override fun openApp(app: SuiteApps): SuiteOpenResult = SuiteOpenResult.UNAVAILABLE
    override fun openAccountSettings(): Boolean = false
}

/** The installed [SuiteNavigator]; [NoSuiteNavigator] until the `Application` installs one. */
object AppSuiteNavigator : SuiteNavigator {
    @Volatile private var installed: SuiteNavigator = NoSuiteNavigator

    fun install(navigator: SuiteNavigator) { installed = navigator }

    override fun open(link: SuiteLink): SuiteOpenResult = installed.open(link)
    override fun openApp(app: SuiteApps): SuiteOpenResult = installed.openApp(app)
    override fun openAccountSettings(): Boolean = installed.openAccountSettings()
}

/** Whether an app's launcher icon is on the launcher. */
enum class SuiteIconState { SHOWN, HIDDEN, NOT_AVAILABLE }

/** The setting of one launcher-alias component, as the package manager reports it. [MANIFEST_DEFAULT] is "never changed: as the manifest says". */
enum class IconComponentState { MANIFEST_DEFAULT, ENABLED, DISABLED }

/**
 * Shows and hides the launcher icons of the suite apps (enabling or disabling their `<activity-alias>`). Implemented on the phone by
 * `data/suite/SuiteIconsAdapter` and installed as [AppSuiteIcons]. The rules are [SuiteIconRules]; the adapter only reads and writes the
 * component setting.
 */
interface SuiteIcons {
    fun state(app: SuiteApps): SuiteIconState

    /** Shows or hides [app]'s icon. False when it cannot be changed (Messages, an app that is not ready, a refusal from the phone). */
    fun setShown(app: SuiteApps, shown: Boolean): Boolean

    /** Puts each icon in the state it should have (a finished app that was never touched is shown). Cheap when nothing changes. */
    fun reconcile()

    /** The colour of [app]'s launcher icon ([AppIconChoice.DEFAULT] is the app's own). */
    fun colour(app: SuiteApps): com.zyke.message.domain.model.AppIconChoice = com.zyke.message.domain.model.AppIconChoice.DEFAULT

    /** Recolours [app]'s launcher icon (a hidden icon takes the colour when it is shown again). False when it cannot be changed. */
    fun setColour(app: SuiteApps, choice: com.zyke.message.domain.model.AppIconChoice): Boolean = false
}

/** The launcher aliases behind a suite app's icon colours: the app's own alias for the default, one alias per other colour. */
object SuiteIconColours {
    /** The colours a suite app's icon can take (Messages has its own list in Appearance). */
    val choices: List<com.zyke.message.domain.model.AppIconChoice> get() = com.zyke.message.domain.model.AppIconChoice.entries

    /** The alias that shows [app]'s icon in [choice], or null for Messages (its icon colours are [com.zyke.message.domain.model.AppIconChoice.aliasName]). */
    fun aliasName(app: SuiteApps, choice: com.zyke.message.domain.model.AppIconChoice): String? {
        val own = app.aliasName ?: return null
        if (choice == com.zyke.message.domain.model.AppIconChoice.DEFAULT) return own
        val name = app.name.lowercase().replaceFirstChar { it.uppercase() }
        return "com.zyke.message.${name}Icon${choice.id.replaceFirstChar { it.uppercase() }}"
    }

    /** Every alias of [app], the default first. */
    fun aliases(app: SuiteApps): List<String> = choices.mapNotNull { aliasName(app, it) }
}

/** Every icon is where it was: previews and tests. */
object NoSuiteIcons : SuiteIcons {
    override fun state(app: SuiteApps): SuiteIconState = if (app.iconCanBeHidden) SuiteIconState.NOT_AVAILABLE else SuiteIconState.SHOWN
    override fun setShown(app: SuiteApps, shown: Boolean): Boolean = false
    override fun reconcile() = Unit
}

/** The installed [SuiteIcons]; [NoSuiteIcons] until the `Application` installs one. */
object AppSuiteIcons : SuiteIcons {
    @Volatile private var installed: SuiteIcons = NoSuiteIcons

    fun install(icons: SuiteIcons) { installed = icons }

    override fun state(app: SuiteApps): SuiteIconState = installed.state(app)
    override fun setShown(app: SuiteApps, shown: Boolean): Boolean = installed.setShown(app, shown)
    override fun reconcile() = installed.reconcile()
    override fun colour(app: SuiteApps): com.zyke.message.domain.model.AppIconChoice = installed.colour(app)
    override fun setColour(app: SuiteApps, choice: com.zyke.message.domain.model.AppIconChoice): Boolean = installed.setColour(app, choice)
}

/** The pure rules behind [SuiteIcons]. A hidden icon is an explicit DISABLED; a never-touched, finished app is shown. */
object SuiteIconRules {
    /** Whether [app]'s icon is on the launcher given the alias's [state]. */
    fun shown(app: SuiteApps, state: IconComponentState): Boolean = !app.iconCanBeHidden || state == IconComponentState.ENABLED

    /** What [SuiteIcons.reconcile] should leave [app]'s alias as, or null to leave it alone. */
    fun reconciled(app: SuiteApps, state: IconComponentState, ready: Boolean = app.ready): IconComponentState? = when {
        !app.iconCanBeHidden -> null
        !ready -> IconComponentState.DISABLED.takeIf { state == IconComponentState.ENABLED }
        state == IconComponentState.MANIFEST_DEFAULT -> IconComponentState.ENABLED
        else -> null
    }

    /** The state to write for a person's choice. */
    fun forChoice(shown: Boolean): IconComponentState = if (shown) IconComponentState.ENABLED else IconComponentState.DISABLED

    fun iconState(app: SuiteApps, state: IconComponentState, ready: Boolean = app.ready): SuiteIconState = when {
        !app.iconCanBeHidden -> SuiteIconState.SHOWN
        !ready -> SuiteIconState.NOT_AVAILABLE
        shown(app, state) -> SuiteIconState.SHOWN
        else -> SuiteIconState.HIDDEN
    }
}
