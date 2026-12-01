package com.zyke.message.di

import com.zyke.message.domain.usecase.ObserveMessagesUseCase
import kotlinx.coroutines.CoroutineScope

/** The inbox pipeline that every screen shares. */
interface InboxParts {
    val observeMessages: ObserveMessagesUseCase
}

internal class InboxModule(
    private val demo: Boolean, private val appScope: CoroutineScope,
    private val messaging: MessagingParts, private val settings: SettingsParts, private val money: MoneyParts,
    private val logos: LogosParts, private val email: EmailParts
) : InboxParts {
    override val observeMessages by lazy { ObserveMessagesUseCase(
        messaging.smsRepository, messaging.messageClassifier,
        categoryOverrides = settings.categoryOverrides, tokenRules = settings.tokenRules, cardRepository = money.cards, senderImages = logos.imageStore, mutedSenders = settings.mutedSenders, nicknameRepository = settings.nicknames, mergeRepository = settings.merges,
        classificationCache = messaging.classificationCache, userState = settings.userMessageState, scope = appScope,
        isReadingPaused = { settings.settings.settings.value.readingPaused },
        manualEntries = money.manualEntries, emailAlerts = email.emailAlerts, setAsides = money.setAsides, learnedTemplates = settings.learnedTemplates, paymentNotes = settings.paymentNotes, customCategories = settings.customCategories, cardBills = money.cardBills, samePayments = money.samePayments,
        legacyKeys = if (demo) null else com.zyke.message.domain.categories.LegacyKeyMigration(settings.categoryOverrides, settings.nicknames, settings.customCategories, logos.imageStore)
    ) }
}
