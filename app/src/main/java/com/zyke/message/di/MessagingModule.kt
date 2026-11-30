package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.cache.EncryptedClassificationCache
import com.zyke.message.data.demo.DemoSmsRepository
import com.zyke.message.data.repository.SmsRepositoryImpl
import com.zyke.message.data.sms.RcsMessageStore
import com.zyke.message.data.sms.SmsDataSource
import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.demo.DemoDataset
import com.zyke.message.domain.repository.ClassificationCache
import com.zyke.message.domain.repository.NoClassificationCache
import com.zyke.message.domain.repository.SmsRepository

/** Reading the phone's texts, classifying them, and the default-messaging-app plumbing for sending and deleting. */
interface MessagingParts {
    val rcsStore: RcsMessageStore
    val smsDataSource: SmsDataSource
    /** The pictures of a picture message, as bytes, read when the message is opened. */
    val mmsPictures: com.zyke.message.domain.mms.MmsPictureSource
    val smsWriter: com.zyke.message.domain.messaging.SmsProviderWriter
    val smsOutbox: com.zyke.message.domain.messaging.SmsOutbox
    val defaultSmsRole: com.zyke.message.data.sms.DefaultSmsRole
    val messagingSettings: com.zyke.message.domain.messaging.MessagingSettingsRepository
    val sendSmsUseCase: com.zyke.message.domain.messaging.SendSmsUseCase
    val deleteMessagesUseCase: com.zyke.message.domain.messaging.DeleteMessagesUseCase
    val markThreadReadUseCase: com.zyke.message.domain.messaging.MarkThreadReadUseCase
    val storeIncomingSmsUseCase: com.zyke.message.domain.messaging.StoreIncomingSmsUseCase
    /** The texts this phone sent, for the conversation view only (never the inbox pipeline). None in Demo mode. */
    val sentTexts: com.zyke.message.domain.messaging.SentTextsRepository
    val smsRepository: SmsRepository
    val messageClassifier: MessageClassifier
    val classificationCache: ClassificationCache
    /** The WhatsApp dialer widget: the country chip's default and the app chosen when two are installed. In memory in Demo mode (the demo's context). */
    val dialerPreferences: com.zyke.message.domain.dialer.DialerPreferences
    /** Asks the launcher to pin the "Chat on WhatsApp" widget; used by its Settings page. */
    val dialerWidgetPinner: com.zyke.message.domain.dialer.DialerWidgetPinner
}

internal class MessagingModule(private val context: Context, private val demo: Boolean, private val demoData: () -> DemoDataset) : MessagingParts {
    private val appContext: Context = context.applicationContext ?: context
    override val rcsStore by lazy { RcsMessageStore(context.applicationContext) }
    override val smsDataSource by lazy { SmsDataSource(context.applicationContext.contentResolver, rcsStore, com.zyke.message.data.sms.MmsDataSource(context.applicationContext.contentResolver)) }
    override val mmsPictures: com.zyke.message.domain.mms.MmsPictureSource by lazy { com.zyke.message.data.sms.MmsPictureReader(context.applicationContext.contentResolver) }

    /** Nothing in Demo mode: nothing is written to the phone and nothing is sent. */
    override val smsWriter: com.zyke.message.domain.messaging.SmsProviderWriter by lazy { if (demo) com.zyke.message.domain.messaging.NoSmsProviderWriter else com.zyke.message.data.sms.SmsProviderWriterImpl(context) }
    override val smsOutbox: com.zyke.message.domain.messaging.SmsOutbox by lazy { if (demo) com.zyke.message.domain.messaging.NoSmsOutbox else com.zyke.message.data.sms.SmsSender(context) }
    override val defaultSmsRole by lazy { com.zyke.message.data.sms.DefaultSmsRole(appContext) }
    override val messagingSettings: com.zyke.message.domain.messaging.MessagingSettingsRepository by lazy { if (demo) com.zyke.message.domain.messaging.InMemoryMessagingSettings() else com.zyke.message.data.repository.MessagingSettingsRepositoryImpl(context) }
    override val sendSmsUseCase by lazy { com.zyke.message.domain.messaging.SendSmsUseCase(smsWriter, smsOutbox, demo) }
    override val deleteMessagesUseCase by lazy { com.zyke.message.domain.messaging.DeleteMessagesUseCase(smsWriter) }
    override val markThreadReadUseCase by lazy { com.zyke.message.domain.messaging.MarkThreadReadUseCase(smsWriter) }
    override val storeIncomingSmsUseCase by lazy { com.zyke.message.domain.messaging.StoreIncomingSmsUseCase(smsWriter) }
    override val sentTexts: com.zyke.message.domain.messaging.SentTextsRepository by lazy { if (demo) com.zyke.message.domain.messaging.NoSentTexts else com.zyke.message.data.repository.SentTextsRepositoryImpl(context) }

    override val smsRepository: SmsRepository by lazy { if (demo) DemoSmsRepository(demoData().messages) else SmsRepositoryImpl(smsDataSource) }
    override val messageClassifier by lazy { MessageClassifier() }
    /**
     * How each message was read, kept encrypted on the phone. Tagged with the app's version and install time, so a
     * new or reinstalled build, which may read messages differently, starts again from the messages themselves.
     */
    override val classificationCache: ClassificationCache by lazy { if (demo) NoClassificationCache else EncryptedClassificationCache(context, cacheTag(context)) }
    override val dialerPreferences: com.zyke.message.domain.dialer.DialerPreferences by lazy { com.zyke.message.data.dialer.DialerPreferencesImpl(context) }
    override val dialerWidgetPinner: com.zyke.message.domain.dialer.DialerWidgetPinner by lazy { com.zyke.message.data.dialer.DialerWidgetPinnerImpl(context) }

    private fun cacheTag(context: Context): String {
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        // Not the install time: updating the app must not throw away what was read, or every update would read the whole
        // inbox again. When the rules change what a message is read as, MessageClassifier.RULES_VERSION is raised instead.
        return "${info?.versionName}-${info?.longVersionCode}-r${MessageClassifier.RULES_VERSION}"
    }
}
