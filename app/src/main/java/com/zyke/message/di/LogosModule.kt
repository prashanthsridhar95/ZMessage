package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.images.ImageStore
import com.zyke.message.domain.repository.SettingsRepository

/** The sender and payee pictures: the store, the logo list that ships with the app and the web addresses the person chose. */
interface LogosParts {
    val imageStore: ImageStore
    /** The logo list that ships with the app (`assets/known_logos.json`): brand to the web address its logo comes from. */
    val bundledLogos: com.zyke.message.data.logo.BundledLogos
    /** The web addresses of the pictures the person chose from the web, kept for "Export logo list" in Settings. Nothing in the demo. */
    val logoList: com.zyke.message.domain.repository.LogoListRepository
}

internal class LogosModule(private val context: Context, private val demo: Boolean, private val settings: () -> SettingsRepository) : LogosParts {
    override val imageStore by lazy {
        ImageStore(context, offline = demo) { settings().settings.value.fetchLogos }.also { store ->
            // The logo list that ships with the app: read once off the main thread, then the screens showing a logo ask again.
            store.webLogos = { bundledLogos.table }
            // A removed picture takes the web address recorded for it along (only a payee's own key, never a message's or an account's).
            store.onChosenRemoved = { key -> if (com.zyke.message.domain.logo.LogoList.keyOf(key) == key) logoList.forget(key) }
            if (!demo) bundledLogos.loadInBackground(store::refresh)
        }
    }
    override val bundledLogos by lazy { com.zyke.message.data.logo.BundledLogos(context) }
    override val logoList: com.zyke.message.domain.repository.LogoListRepository by lazy { if (demo) com.zyke.message.domain.repository.NoLogoList else com.zyke.message.data.repository.LogoListRepositoryImpl(context) }
}
