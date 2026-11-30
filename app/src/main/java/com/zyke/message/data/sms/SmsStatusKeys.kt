package com.zyke.message.data.sms

/** The names the sent / delivered reports of a text carry between [SmsSender] and the receiver that handles them. Row and part number only. */
object SmsStatusKeys {
    /** The receiver that handles the reports, named by class so the data layer does not import the entry points. */
    const val RECEIVER_CLASS = "com.zyke.message.notifications.SmsStatusReceiver"
    const val ACTION_SENT = "com.zyke.message.action.SMS_SENT"
    const val ACTION_DELIVERED = "com.zyke.message.action.SMS_DELIVERED"
    const val EXTRA_ROW = "row"
    const val EXTRA_LAST_PART = "last_part"
}
