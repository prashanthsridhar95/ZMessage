package com.zyke.message.data.repository

import android.content.Context
import com.zyke.message.domain.model.AppSettings
import com.zyke.message.domain.model.ThemeMode
import com.zyke.message.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepositoryImpl(context: Context) : SettingsRepository {

    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(
        AppSettings(
            screenProtection = prefs.getBoolean(SCREEN_PROTECTION, false),
            themeMode = ThemeMode.fromStored(prefs.getString(THEME_MODE, null)),
            fetchLogos = prefs.getBoolean(FETCH_LOGOS, true),
            appLock = prefs.getBoolean(APP_LOCK, false),
            morningDigest = prefs.getBoolean(MORNING_DIGEST, false),
            refreshBalancesBeforeDigest = prefs.getBoolean(REFRESH_BALANCES, false),
            liveAlerts = prefs.getBoolean(LIVE_ALERTS, false),
            readingPaused = prefs.getBoolean(READING_PAUSED, false),
            weeklySummary = prefs.getBoolean(WEEKLY_SUMMARY, false),
            headsUp = prefs.getBoolean(HEADS_UP, false),
            lowBalanceFloor = prefs.getString(LOW_BALANCE_FLOOR, null)?.toBigDecimalOrNull(),
            hideAmounts = prefs.getBoolean(HIDE_AMOUNTS, false),
            authForAmounts = prefs.getBoolean(AUTH_FOR_AMOUNTS, true),
            revealDuration = com.zyke.message.domain.privacy.RevealDuration.fromStored(prefs.getString(REVEAL_DURATION, null)),
            accent = com.zyke.message.domain.model.AccentColor.fromStored(prefs.getString(ACCENT, null)),
            customAccent = com.zyke.message.domain.model.ColorMath.parseHex(prefs.getString(CUSTOM_ACCENT, null)),
            appIcon = com.zyke.message.domain.model.AppIconChoice.fromStored(prefs.getString(APP_ICON, null)),
            performanceMode = com.zyke.message.domain.model.PerformanceMode.fromStored(prefs.getString(PERFORMANCE_MODE, null)),
            hapticFeedback = prefs.getBoolean(HAPTIC_FEEDBACK, true),
            appAccents = readAppAccents(prefs)
        )
    )
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    override fun setScreenProtection(enabled: Boolean) {
        prefs.edit().putBoolean(SCREEN_PROTECTION, enabled).apply()
        _settings.value = _settings.value.copy(screenProtection = enabled)
    }

    override fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    override fun setFetchLogos(enabled: Boolean) {
        prefs.edit().putBoolean(FETCH_LOGOS, enabled).apply()
        _settings.value = _settings.value.copy(fetchLogos = enabled)
    }

    override fun setAppLock(enabled: Boolean) {
        prefs.edit().putBoolean(APP_LOCK, enabled).apply()
        _settings.value = _settings.value.copy(appLock = enabled)
    }

    override fun setMorningDigest(enabled: Boolean) {
        prefs.edit().putBoolean(MORNING_DIGEST, enabled).apply()
        _settings.value = _settings.value.copy(morningDigest = enabled)
    }

    override fun setRefreshBalancesBeforeDigest(enabled: Boolean) {
        prefs.edit().putBoolean(REFRESH_BALANCES, enabled).apply()
        _settings.value = _settings.value.copy(refreshBalancesBeforeDigest = enabled)
    }

    override fun setLiveAlerts(enabled: Boolean) {
        prefs.edit().putBoolean(LIVE_ALERTS, enabled).apply()
        _settings.value = _settings.value.copy(liveAlerts = enabled)
    }

    override fun setReadingPaused(paused: Boolean) {
        prefs.edit().putBoolean(READING_PAUSED, paused).apply()
        _settings.value = _settings.value.copy(readingPaused = paused)
    }

    override fun setWeeklySummary(enabled: Boolean) {
        prefs.edit().putBoolean(WEEKLY_SUMMARY, enabled).apply()
        _settings.value = _settings.value.copy(weeklySummary = enabled)
    }

    override fun setHeadsUp(enabled: Boolean) {
        prefs.edit().putBoolean(HEADS_UP, enabled).apply()
        _settings.value = _settings.value.copy(headsUp = enabled)
    }

    override fun setLowBalanceFloor(floor: java.math.BigDecimal?) {
        prefs.edit().apply { if (floor == null) remove(LOW_BALANCE_FLOOR) else putString(LOW_BALANCE_FLOOR, floor.toPlainString()) }.apply()
        _settings.value = _settings.value.copy(lowBalanceFloor = floor)
    }

    override fun setHideAmounts(enabled: Boolean) {
        prefs.edit().putBoolean(HIDE_AMOUNTS, enabled).apply()
        _settings.value = _settings.value.copy(hideAmounts = enabled)
    }

    override fun setRevealDuration(duration: com.zyke.message.domain.privacy.RevealDuration) {
        prefs.edit().putString(REVEAL_DURATION, duration.id).apply()
        _settings.value = _settings.value.copy(revealDuration = duration)
    }

    override fun setAuthForAmounts(enabled: Boolean) {
        prefs.edit().putBoolean(AUTH_FOR_AMOUNTS, enabled).apply()
        _settings.value = _settings.value.copy(authForAmounts = enabled)
    }

    override fun setCustomAccent(argb: Long) {
        val hex = com.zyke.message.domain.model.ColorMath.formatHex(argb)
        prefs.edit().putString(CUSTOM_ACCENT, hex).putString(ACCENT, com.zyke.message.domain.model.AccentColor.CUSTOM.name).apply()
        _settings.value = _settings.value.copy(
            accent = com.zyke.message.domain.model.AccentColor.CUSTOM,
            customAccent = com.zyke.message.domain.model.ColorMath.parseHex(hex)
        )
    }

    override fun setAccent(accent: com.zyke.message.domain.model.AccentColor) {
        prefs.edit().putString(ACCENT, accent.name).apply()
        _settings.value = _settings.value.copy(accent = accent)
    }

    override fun setAppAccent(app: com.zyke.message.domain.suite.SuiteApps, accent: com.zyke.message.domain.model.AppAccent) {
        val edit = prefs.edit()
        if (accent.isSystem) {
            edit.remove(APP_ACCENT_PREFIX + app.id).remove(APP_CUSTOM_PREFIX + app.id)
        } else {
            val stored = if (accent.own) com.zyke.message.domain.model.AppAccent.OWN_STORED else accent.accent.name
            edit.putString(APP_ACCENT_PREFIX + app.id, stored)
            accent.custom?.let { edit.putString(APP_CUSTOM_PREFIX + app.id, com.zyke.message.domain.model.ColorMath.formatHex(it)) }
        }
        edit.apply()
        val map = _settings.value.appAccents.toMutableMap()
        if (accent.isSystem) map.remove(app) else map[app] = accent
        _settings.value = _settings.value.copy(appAccents = map)
    }

    override fun setPerformanceMode(mode: com.zyke.message.domain.model.PerformanceMode) {
        prefs.edit().putString(PERFORMANCE_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(performanceMode = mode)
    }

    override fun setHapticFeedback(enabled: Boolean) {
        prefs.edit().putBoolean(HAPTIC_FEEDBACK, enabled).apply()
        _settings.value = _settings.value.copy(hapticFeedback = enabled)
    }

    override fun setAppIcon(icon: com.zyke.message.domain.model.AppIconChoice) {
        prefs.edit().putString(APP_ICON, icon.id).apply()
        _settings.value = _settings.value.copy(appIcon = icon)
    }

    private companion object {
        const val APP_ICON = "app_icon"
        const val HAPTIC_FEEDBACK = "haptic_feedback"
        const val PERFORMANCE_MODE = "performance_mode"
        const val HIDE_AMOUNTS = "hide_amounts"
        const val AUTH_FOR_AMOUNTS = "auth_for_amounts"
        const val REVEAL_DURATION = "reveal_duration"
        const val ACCENT = "accent"
        const val CUSTOM_ACCENT = "custom_accent"
        const val WEEKLY_SUMMARY = "weekly_summary"
        const val HEADS_UP = "heads_up"
        const val LOW_BALANCE_FLOOR = "low_balance_floor"
        const val READING_PAUSED = "reading_paused"
        const val LIVE_ALERTS = "live_alerts"
        const val FETCH_LOGOS = "fetch_logos"
        const val SCREEN_PROTECTION = "screen_protection"
        const val THEME_MODE = "theme_mode"
        const val APP_LOCK = "app_lock"
        const val MORNING_DIGEST = "morning_digest"
        const val REFRESH_BALANCES = "refresh_balances_before_digest"
    }
}

/** Each suite app's chosen colour, as saved by [SettingsRepositoryImpl.setAppAccent]; an app with none keeps its own. */
private const val APP_ACCENT_PREFIX = "app_accent_"
private const val APP_CUSTOM_PREFIX = "app_custom_accent_"

private fun readAppAccents(
    prefs: android.content.SharedPreferences
): Map<com.zyke.message.domain.suite.SuiteApps, com.zyke.message.domain.model.AppAccent> =
    com.zyke.message.domain.suite.SuiteApps.entries.mapNotNull { app ->
        val stored = prefs.getString(APP_ACCENT_PREFIX + app.id, null) ?: return@mapNotNull null
        if (stored == com.zyke.message.domain.model.AppAccent.OWN_STORED) {
            return@mapNotNull app to com.zyke.message.domain.model.AppAccent.OWN
        }
        val accent = com.zyke.message.domain.model.AppAccent(
            com.zyke.message.domain.model.AccentColor.fromStored(stored),
            com.zyke.message.domain.model.ColorMath.parseHex(prefs.getString(APP_CUSTOM_PREFIX + app.id, null))
        )
        if (accent.isSystem) null else app to accent
    }.toMap()
