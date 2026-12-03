package com.zyke.message.domain.repository

import com.zyke.message.domain.model.AppSettings
import com.zyke.message.domain.model.ThemeMode
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val settings: StateFlow<AppSettings>

    fun setScreenProtection(enabled: Boolean)

    fun setThemeMode(mode: ThemeMode)

    fun setFetchLogos(enabled: Boolean)

    fun setAppLock(enabled: Boolean)

    fun setMorningDigest(enabled: Boolean)

    fun setLiveAlerts(enabled: Boolean)

    fun setRefreshBalancesBeforeDigest(enabled: Boolean) = Unit

    fun setReadingPaused(paused: Boolean) = Unit

    fun setWeeklySummary(enabled: Boolean) = Unit

    fun setHeadsUp(enabled: Boolean) = Unit

    fun setLowBalanceFloor(floor: java.math.BigDecimal?) = Unit

    fun setHideAmounts(enabled: Boolean) = Unit

    fun setAuthForAmounts(enabled: Boolean) = Unit

    fun setRevealDuration(duration: com.zyke.message.domain.privacy.RevealDuration) = Unit

    fun setAccent(accent: com.zyke.message.domain.model.AccentColor) = Unit

    /** The colour of one suite app; [com.zyke.message.domain.model.AccentColor.DEFAULT] goes back to the app's own. */
    fun setAppAccent(app: com.zyke.message.domain.suite.SuiteApps, accent: com.zyke.message.domain.model.AppAccent) = Unit

    /** Chooses [AccentColor.CUSTOM] with this seed (0xFFRRGGBB). */
    fun setCustomAccent(argb: Long) = Unit

    /** Remembers the launcher icon colour; the caller switches the manifest alias (AppIconSwitcher). */
    fun setAppIcon(icon: com.zyke.message.domain.model.AppIconChoice) = Unit

    fun setPerformanceMode(mode: com.zyke.message.domain.model.PerformanceMode) = Unit

    fun setHapticFeedback(enabled: Boolean) = Unit
}
