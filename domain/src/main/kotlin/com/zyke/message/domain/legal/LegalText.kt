package com.zyke.message.domain.legal

/** One paragraph of a section: an optional bold lead-in and the text under it. */
data class LegalItem(val heading: String?, val body: String)

/** A titled part of the Privacy and terms page: a short introduction and the items under it. */
data class LegalSection(val id: String, val title: String, val intro: String, val items: List<LegalItem> = emptyList())

/**
 * The words of the Privacy and terms page, as plain data so they can be tested: every manifest permission is explained,
 * every network host is named, and nothing here depends on Android.
 *
 * This text is a plain-language description of what the app does and the rules for using it. It is not legal advice and has
 * not been reviewed by a lawyer; docs/LEGAL_NOTES.md says what still has to be decided before a public release.
 */
object LegalText {
    const val TITLE = "Privacy and terms"

    /** The Android permissions the manifest asks for (the part after `android.permission.`), each explained in [sections]. */
    val permissions: List<String> = listOf(
        "READ_SMS", "RECEIVE_SMS", "SEND_SMS", "RECEIVE_MMS", "RECEIVE_WAP_PUSH", "WRITE_SMS", "INTERNET", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED",
        "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_DATA_SYNC", "POST_PROMOTED_NOTIFICATIONS",
        "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION",
        "READ_CONTACTS", "WRITE_CONTACTS", "READ_CALENDAR", "WRITE_CALENDAR", "CALL_PHONE", "READ_CALL_LOG", "WRITE_CALL_LOG",
        "READ_PHONE_STATE", "BLUETOOTH", "BLUETOOTH_CONNECT",
        "USE_FULL_SCREEN_INTENT", "WAKE_LOCK", "VIBRATE", "RECORD_AUDIO", "FOREGROUND_SERVICE_MICROPHONE",
        "FOREGROUND_SERVICE_PHONE_CALL"
    )

    const val HOST_GOOGLE = "www.google.com"
    const val HOST_DUCKDUCKGO = "icons.duckduckgo.com"
    const val HOST_YAHOO_PRICES = "query1.finance.yahoo.com"
    const val HOST_YAHOO_SEARCH = "query2.finance.yahoo.com"
    const val HOST_FLIGHTRADAR = "api.flightradar24.com"
    const val HOST_TRAINS = "indianrailapi.com"
    const val HOST_GOOGLE_APIS = "www.googleapis.com"
    const val HOST_OSM_TILES = "tile.openstreetmap.org"

    /**
     * Every fixed internet address the app can ask. A test compares this with the hosts written in the code, so the page cannot
     * drift from it. (A brand's own website is also asked for its icon, from a fixed list of well-known brands in the app.)
     */
    val networkHosts: Set<String> = setOf(
        HOST_GOOGLE, HOST_DUCKDUCKGO, HOST_YAHOO_PRICES, HOST_YAHOO_SEARCH, HOST_FLIGHTRADAR, HOST_TRAINS, HOST_GOOGLE_APIS, HOST_OSM_TILES
    )

    /**
     * The four mail servers the app can connect to, only after the person switched on "Read bank alert emails" and connected one of
     * them. They are not web addresses (the connection is a direct secure one on port ${com.zyke.message.domain.email.EmailProvider.PORT}), so
     * they are listed apart from [networkHosts]; a test pins them to the provider list in the code and to the privacy notes.
     */
    val mailHosts: Set<String> get() = com.zyke.message.domain.email.EmailProvider.hosts

    private val onPhone = LegalSection(
        id = "on-phone",
        title = "What stays on your phone",
        intro = "${LegalInfo.APP_NAME} has no account, no advertising, no analytics and no crash reporter. It reads your texts on the " +
            "phone and works out payments, bills and codes there.",
        items = listOf(
            LegalItem("Your messages", "Message text is read from the phone's SMS store and kept in memory. A copy is also kept in a database on the phone where every entry is encrypted with a key that never leaves the phone's secure hardware. Message text is never sent to us or to anyone else."),
            LegalItem("What you enter", "Budgets, cards (last four digits only), plans, goals, reminders, notes, names and settings are saved in the app's private storage."),
            LegalItem("Cookies", "The app sets no cookies and has no cookie banner. One exception: if you choose \"From the web\" to find a picture for a sender, a Google Images page opens inside the app and Google's page may use its own cookies, as it would in a browser."),
            LegalItem("Spending places (off until you switch on \"Remember where I spend\")", "When a purchase text arrives, the phone is asked once where it is. The position (rounded to about 11 metres), how exact it was and the time are saved on this phone, tied to that one text by a one-way code, and used only to show the Where section of a payment and the Spending map. They are never uploaded, never written to the log, left out of backups unless you turn on \"Include places in my backup\", and removed when the text is deleted, after the number of months you choose (24 by default), or when you tap Delete all places. Place names, if shown, come from the phone's own geocoder, which may contact a remote service; you can turn names off."),
            LegalItem(
                "On-device AI (off until you switch it on)",
                "If you switch on \"On-device AI\" in Settings, parts of a message you ask about, or a question you type in Search, are given to Gemini Nano, a language model that runs on this phone inside Google's AI Core service. It runs on the phone only: the app has no cloud fallback and sends nothing to a server for it. Answers can be wrong, so each one is checked against your message or the app's own figures and nothing is saved until you confirm. The AI never works out your totals; the app does. If you switch on the morning digest line, a sentence for the next morning's digest is prepared while the app is open and only read, never asked for, when the digest is posted. What it suggested is kept in a private file on the phone (left out of backups and exports) until you clear it in Settings."
            ),
            LegalItem(
                "Bank alert emails (off until you switch on \"Read bank alert emails\" and connect a mailbox)",
                "The alert emails a bank sends are read on the phone and turned into payments like the texts. Only the parsed facts (amount, who, last four digits, reference number, time) and a short snippet with its digits, names and links masked are kept, in a private file that is left out of backups and exports; the email itself, its subject and the sender's address are not kept. Your app password is kept sealed with a key in the phone's secure hardware, never backed up, never logged. You can disconnect, or delete the alerts, in Settings, Email alerts, and \"Delete all my data\" removes them too."
            ),
            LegalItem("Logs", "A small log of start-up steps and crash details (screen and function names, never message text, amounts or names) stays on the phone. It leaves only if you choose Share logs and pick an app.")
        )
    )

    private val leaves = LegalSection(
        id = "leaves",
        title = "What leaves the phone, and when",
        intro = "Only the features below use the internet or send a text. Each is described with exactly what is sent and to whom. " +
            "None of them ever sends message text, amounts or account numbers.",
        items = listOf(
            LegalItem(
                "Brand logos (on by default, can be turned off in Settings)",
                "To show a bank's or airline's logo, the app asks a public icon service for the logo of a well-known website, so the website name (for example hdfcbank.com) is sent. It asks the brand's own website, then $HOST_GOOGLE, then $HOST_DUCKDUCKGO. Your phone's address is visible to those servers, as with any web request. The logos belong to their owners and are shown only to identify the sender."
            ),
            LegalItem(
                "Logos from the app's own logo list (same switch as brand logos)",
                "The app comes with a list of brand names and, for each, the web address of its logo. When such a brand is on screen and you have not chosen a picture of your own for it, the app asks that address for the picture, once, and keeps it on your phone. The request is an ordinary https request for the picture and nothing else: no cookies, no message text, name, amount or number, and it follows a redirect only within the same site. The site that holds the picture can see your phone's address and which logo was asked for, as with any web request, so it can tell that a payment to that brand shows on your phone. The hosts are the ones named in the app's list, which is part of the app. Turn off \"Fetch brand logos\" and none is asked for; the demo never asks. Separately, when you choose a picture with \"From the web\", the app remembers its web address with the shop's name on your phone (and in your backup, like your other names). Nothing is sent from there unless you choose Export logo list in Settings and share the file yourself; it holds only shop names and web addresses."
            ),
            LegalItem(
                "Picture for a sender (only when you tap \"From the web\")",
                "A Google Images search for the sender's name opens inside the app on $HOST_GOOGLE, as if you had typed the name into Google. The picture you tap is downloaded once."
            ),
            LegalItem(
                "Market prices (off until you switch them on)",
                "The tickers in your watch list, and the letters you type into the add-stock box while you type, go to Yahoo Finance ($HOST_YAHOO_PRICES for prices and $HOST_YAHOO_SEARCH for name suggestions). What you type is not stored."
            ),
            LegalItem(
                "Live flight status (off until you switch it on)",
                "An airline code and flight number, such as 6E2345, go to Flightradar24 ($HOST_FLIGHTRADAR). The day, the booking reference, your name and message text are never sent. While a flight is about to leave or in the air, the app asks again every 30 seconds."
            ),
            LegalItem(
                "Live train status (off until you add your own key and switch it on)",
                "A five-digit train number, such as 12633, the day that run started and your own train data key go to Live Train Status, Indian Rail API ($HOST_TRAINS), over a secure (HTTPS) connection. You get the key from that service and paste it into Settings. It stays on this phone: it is not backed up and is never written to the log, a notification or a report you share. Your stations, the booking reference (PNR), your name and message text are never sent. While a train is about to leave your station or under way, and only while its card is open or its notification is on, the app asks again every 30 seconds. Every answer may count against your plan with that service, which may limit requests; Settings shows how many requests were made today. That service's own terms and prices apply and have not been checked by this app, so read them before you rely on it."
            ),
            LegalItem(
                "Backup to your own Google Drive (off until you switch it on and sign in)",
                "One file, encrypted on the phone with a key made from your PIN or passphrase, is uploaded to the private app folder of your own Google Drive ($HOST_GOOGLE_APIS, scope drive.appdata, which cannot see anything else in your Drive). Google receives the encrypted file and your sign-in; we receive nothing. The file holds your setup, never messages. Android's own Auto Backup may also keep that one encrypted file in your Google account."
            ),
            LegalItem(
                "Map pictures (only when you open the Spending map)",
                "The map page shows pictures from OpenStreetMap ($HOST_OSM_TILES). Only the numbers of the map squares you are looking at (zoom, column, row) are requested, over a secure (HTTPS) connection, with the name of this app and no cookies. Your spending places, amounts and messages are never sent. Because a square's number tells roughly which part of the world you are looking at, OpenStreetMap's servers can see that, and your phone's address, as with any map. Squares are kept on the phone for a while so the map works offline; nothing is requested while the map is closed. Map data is by OpenStreetMap contributors (ODbL). In Demo mode no map picture is requested at all."
            ),
            LegalItem(
                "Bank alert emails (off until you switch on \"Read bank alert emails\", add an app password and connect)",
                "The app signs in to your mail provider over a secure (TLS) connection, from the first byte, with the address and the app password you gave it, to one of ${mailHosts.sorted().joinToString(", ")} (the provider you chose; there is no other choice and no unsecured fallback). It asks the server for the emails from a fixed list of bank addresses (shown in Settings) since a date, reads only those, never marks, moves, flags or deletes anything, and signs out. Every other email in your mailbox is never asked for. Your provider sees the sign-in, your phone's address and a search for those sender addresses, as it would from any mail app. Email text is never sent to us or to anyone else. The password stays on the phone. Create an app password only for this; never type your normal password. Gmail and some other providers need two-step verification for app passwords, Microsoft may refuse them, and the app has not been run against a real mailbox, so whether your provider accepts it is not promised. The wording of bank emails is also not checked against real ones: an email the app does not understand is shown, masked, in \"Messages not understood\"."
            ),
            LegalItem(
                "Texts the app sends, only when you confirm",
                "Sharing codes: if you switch on \"Share codes\" and add people, a login code from an allowed service (for example a streaming service) is texted from your SIM to those people, with the service name and nothing else. Bank, payment, government and other sensitive codes are never sent. Check balance by SMS: the first time for a bank, a screen shows the exact number and words and one text goes from your SIM to your bank's enquiry number when you tap Send. That screen has a box, ticked unless you untick it, \"Always send without asking for this bank\"; after that, one tap on Check balance sends the same text at once and the button shows a progress until the reply arrives. You can turn the question back on under the account's menu, Balance check settings. Refresh balances before my digest (off until you switch it on, and only with the morning digest on): about 5 minutes before the digest, Zyke sends that same text, at once and without asking, to the enquiry number of each bank you confirmed this way, at most once a day for an account and never twice within 6 hours; it sends nothing in airplane mode or in the demo, and the digest goes out on time with whatever replies have arrived. These are ordinary texts, not internet requests; your mobile plan may charge for them."
            ),
            LegalItem(
                "Contact picker",
                "When you add a person for code sharing you can choose one from your contacts. The app uses the phone's own picker " +
                    "and receives only the one name and number you pick, which needs no permission. The separate Zyke Contacts app " +
                    "has its own permissions, explained under Permissions and why."
            ),
            LegalItem(
                "The AI model (only if you switch on On-device AI)",
                "This app makes no request for it. The first time, Google's AI Core service on the phone, or Google Play services, may download the Gemini Nano model over the internet and update it later, on its own schedule and under Google's own terms. Your messages are not part of that download. Ask for it in Settings, On-device AI, on Wi-Fi if you can."
            ),
            LegalItem(
                "Chat on WhatsApp widget (only when you tap Open WhatsApp)",
                "The \"Chat on WhatsApp\" widget opens a number pad. When you tap Open WhatsApp, the app launches WhatsApp (or WhatsApp Business, or your browser if neither is installed) with the number you typed, as an ordinary wa.me link handed to the phone. Zyke launches WhatsApp with the number you typed and never sees your chats: the app makes no internet request of its own for it, and never stores or logs the number. After the hand-over, WhatsApp's own terms and privacy policy apply. To know which of the two WhatsApp apps are installed, the app asks the phone about those two package names only (the manifest's queries list); it reads no other list of apps. Only the country code you choose and, if both apps are installed, the app you choose are remembered, on the phone."
            ),
            LegalItem(
                "Files and reports you share",
                "Exports, backups and the parsing report go nowhere unless you pick an app in the share sheet. Check a file before you send it."
            )
        )
    )

    private val permissionsSection = LegalSection(
        id = "permissions",
        title = "Permissions and why",
        intro = "Android asks you for the sensitive ones when they are needed. You can take any of them back in the phone's settings.",
        items = listOf(
            LegalItem("READ_SMS", "Reads the texts on the phone, and the text of picture messages (MMS) kept in the phone's message store, so they can be organised into payments, bills and codes. A picture is read only when you open that message, and is shrunk while it is read. Unless you make Zyke your default messaging app (see WRITE_SMS), the app never writes to or deletes your messages."),
            LegalItem("RECEIVE_SMS", "Hears about a new text the moment it arrives, for live alerts and code sharing. Off until you choose those features. The text is read in memory and dropped, unless Zyke is your default messaging app: then the system hands every new text to Zyke, which saves it in the phone's message store and shows a notification."),
            LegalItem("SEND_SMS", "Sends a text from your SIM: for \"Share codes\", \"Check balance by SMS\" and \"Refresh balances before my digest\", and, once you make Zyke your default messaging app, for the texts you write yourself in the composer and the quick reply from the phone app. Asked for when you first use one. Zyke never sends a text you did not ask for. Because this permission can cost money and be misused, Google Play restricts it, so this app is installed directly rather than from Google Play."),
            LegalItem("RECEIVE_MMS and RECEIVE_WAP_PUSH", "Only for \"Default messaging app\", which you must choose yourself. Once Zyke is your default, Android delivers the notice of a picture or group message (MMS) to it. Zyke cannot open those yet: it leaves a plain note in the conversation saying one arrived. Without the default role the system sends nothing to Zyke through these."),
            LegalItem("WRITE_SMS", "Only for \"Default messaging app\". The phone lets only the default messaging app save texts, mark them read and delete them. Once you choose Zyke, it saves the texts that arrive, the ones you send, and your reads and deletes in the phone's message store, exactly as your old messaging app did, so other apps and backups still see them. Zyke checks it is the default before every such write. Nothing is sent anywhere by this: messages stay on the phone, and a text you send goes through your carrier like any text."),
            LegalItem("INTERNET", "Used only by the features listed under \"What leaves the phone\", to the hosts named there."),
            LegalItem("POST_NOTIFICATIONS", "Shows reminders, code buttons, the morning summary and the flight notification. Optional."),
            LegalItem("RECEIVE_BOOT_COMPLETED", "Puts your reminder and morning-summary alarms back after the phone restarts."),
            LegalItem("FOREGROUND_SERVICE and FOREGROUND_SERVICE_DATA_SYNC", "Keep two jobs going with a visible notification: reading a very large inbox month by month, and (only with live flight or train status on) following a flight or train that is about to leave or under way."),
            LegalItem("POST_PROMOTED_NOTIFICATIONS", "Lets the flight notification appear as a Live Update on Android 16 and later. It gives no access to anything."),
            LegalItem("ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION", "Used for one quick location fix when a purchase text arrives, only if you switched on \"Remember where I spend\". The app never follows you around: no polling, no geofencing, no background service, no Google Play services. Asked for when you switch that on."),
            LegalItem("ACCESS_BACKGROUND_LOCATION", "Texts arrive while the app is closed, so the one fix has to be allowed in the background (Android calls this \"Allow all the time\"). It is used for that one fix per purchase text and for nothing else. You can take it back in the phone's settings at any time; places already saved stay until you delete them."),
            LegalItem(
                "READ_CONTACTS and WRITE_CONTACTS",
                "Only for the Zyke Contacts app in this install. READ_CONTACTS shows the people already on the phone, including " +
                    "those your Google account has synced to it, and the name behind a number; Zyke Phone shows those names too. " +
                    "It is asked the first time you open Zyke Contacts, after a screen that says why. WRITE_CONTACTS is asked only " +
                    "when you first save, edit, delete or join a contact, and everything you change goes to the account you pick, " +
                    "as it would from the phone's own contacts app. Contacts are read when needed and kept in memory: none is " +
                    "copied into Zyke's files, backups or logs, and none is sent anywhere. Zyke never signs in to Google: " +
                    "Google's own sync on the phone moves your changes, if you have it switched on."
            ),
            LegalItem(
                "READ_CALENDAR and WRITE_CALENDAR",
                "Only for the Zyke Calendar app in this install. READ_CALENDAR shows the events and calendars already on " +
                    "the phone, including your Google calendars that the phone has synced, and their reminders and guests. It " +
                    "is asked the first time you open Zyke Calendar, after a screen that says why. WRITE_CALENDAR is asked " +
                    "only when you first add, change or delete an event, and it goes to the calendar you pick, as it would " +
                    "from the phone's own calendar app. Events are read when needed and held in memory: none is copied into " +
                    "Zyke's files, backups or logs, and none is sent anywhere. Zyke never signs in to Google: Google's own " +
                    "sync on the phone moves your changes, if you have it switched on. \"Bills and payments\" (off until you " +
                    "switch it on) draws the bills and payments Zyke Message already knows on the calendar, read only; when " +
                    "you add one to your calendar, no amount is put in the event."
            ),
            LegalItem(
                "BLUETOOTH_CONNECT and BLUETOOTH (Nearby devices)",
                "Only for Zyke Phone: telling your headphones from your watch, so a call starts on your headphones or earphones " +
                    "and never on your watch. It reads the names and the kind (headphones, watch) of the Bluetooth devices the call " +
                    "can use, while a call is on. BLUETOOTH_CONNECT is asked only when you tap \"Headphones, not your watch\" in " +
                    "Zyke Phone's settings; before Android 12 the install-time BLUETOOTH permission reads the same. Without it the " +
                    "device's name tells a watch. Zyke never scans for devices, and nothing about them is stored, logged or sent."
            ),
            LegalItem(
                "CALL_PHONE, READ_CALL_LOG, WRITE_CALL_LOG and READ_PHONE_STATE",
                "Only for the Zyke Phone app in this install. READ_CALL_LOG shows your recent calls and the history with one " +
                    "number; it is asked the first time you open Recents, after a screen that says why. CALL_PHONE lets Zyke " +
                    "place the call the moment you tap Call; it is asked once, at the first tap, and if you say no the phone's " +
                    "own dial pad opens with the number filled in. WRITE_CALL_LOG is asked only when you first delete a call " +
                    "or clear your history, and Zyke changes nothing else in the call log. READ_PHONE_STATE only lists the SIMs that " +
                    "can place a call (their names, such as your carrier), so a phone with two SIMs shows a Call button for each and " +
                    "you can choose the SIM for calls, and reads which network a call is on (VoLTE, Wi-Fi Calling, 3G) for the line " +
                    "under it on the call screen; nothing else about the phone is read. The call itself and its screen are " +
                    "your phone's own unless you choose Zyke Phone as your default phone app (Zyke Phone, Default phone app; " +
                    "you can switch back any time in Android settings): then Zyke Phone shows the incoming, dialling and " +
                    "ongoing call screens and their buttons, and never screens or listens to a call (a number you block goes on the " +
                    "phone's own blocked list, and the phone turns its calls and texts away (recording is a separate, " +
                    "opt-in feature, described below). " +
                    "The call log is read when needed and kept in memory only: none of it is copied into Zyke's files, " +
                    "backups or logs, and none is sent anywhere. Google Play limits these permissions to default phone and " +
                    "messaging apps, so Zyke is meant to be installed directly, not from the Play Store."
            ),
            LegalItem(
                "USE_FULL_SCREEN_INTENT",
                "Only if you choose Zyke Phone as your default phone app. It lets an incoming call open its screen over the lock " +
                    "screen, as a phone's own call screen does; while you are using the phone it shows as a notification at the top " +
                    "instead. Nothing is sent anywhere. Android may ask you to allow it. Your phone's emergency calls never depend on Zyke."
            ),
            LegalItem(
                "WAKE_LOCK and VIBRATE",
                "Only if you choose Zyke Phone as your default phone app. WAKE_LOCK is used for one thing: the proximity lock that " +
                    "turns the screen off while you hold the phone to your ear during a call, and on again when you take it away. " +
                    "It is released the moment the call ends, goes on hold, moves to the speaker or a headset, or you open the " +
                    "keypad. It never keeps the phone awake. VIBRATE gives a short buzz when your call connects, ends or fails, " +
                    "and follows your haptic setting. Neither sends or stores anything."
            ),
            LegalItem(
                "FOREGROUND_SERVICE_PHONE_CALL",
                "Only if you choose Zyke Phone as your default phone app. While a call is on, Zyke Phone's call service runs in the " +
                    "foreground, so Android shows the call's notification (the name, Hang up and the timer) in the status bar and " +
                    "the notification shade when you leave the call screen, as it does for the phone's own app. It stops when the " +
                    "call ends. Nothing is read, sent or stored by it."
            ),
            LegalItem(
                "The four Zyke apps (SUITE_LINK)",
                "Zyke comes as four apps: Zyke Message, Zyke Phone, Zyke Contacts and Zyke Calendar. Each asks only for the " +
                    "permissions of its own features, and each works on its own. One opens another only through a door that Android " +
                    "keeps for apps signed with the same key (Zyke's own permission, SUITE_LINK, which no other app can hold). " +
                    "Only the thing you tapped passes through it (a number, a contact, a day or an event), never your data."
            ),
            LegalItem(
                "RECORD_AUDIO and FOREGROUND_SERVICE_MICROPHONE",
                "Only for \"Record call\" in Zyke Phone, and only if you choose Zyke Phone as your default phone app. Zyke never " +
                    "records until you have read the explanation and agreed, and asks for the microphone only at that moment. A " +
                    "recording uses your microphone: it hears you, and the other person only if the speaker is on (a few phones allow " +
                    "more; each recording says \"Both sides\" or \"Your side\"). While it runs Android shows a notification, which the " +
                    "second permission allows. Recordings are saved only in Zyke's private storage on this phone (not in backups, not " +
                    "uploaded, deleted with Delete all my data, or automatically after the days you choose). Emergency calls are never " +
                    "recorded. Recording laws differ by country and state: in many places you must tell the other person or get their " +
                    "agreement, and you are responsible for recording lawfully."
            ),
            LegalItem("Notification access (a system setting, not a normal permission)", "If you allow it, the app reads incoming chat (RCS) notifications from your messaging app so those messages can be organised too: the sender and the text the notification shows, never a banner image or a button. Chat messages are not in the phone's message store, so this is the only way the app can see them. It is off until you allow it in the phone's settings and keeps up to 2000 messages on the phone.")
        )
    )

    private val control = LegalSection(
        id = "control",
        title = "Your control",
        intro = "You decide what the app does.",
        items = listOf(
            LegalItem("Hide amounts", "Shows every amount as dots, in the app, in notifications and in the widget, until you confirm with your screen lock."),
            LegalItem("App lock and screenshots", "Ask for your fingerprint, face or screen lock when you return to the app, and block screenshots and the recent-apps preview."),
            LegalItem("Switch features off", "Logos, market prices, flight and train status, live alerts, code sharing, reading bank alert emails, on-device AI (each of its features on its own) and backups can each be switched off in Settings. Reading messages can be paused."),
            LegalItem("Backups", "Backups are off until you switch them on. Switching Drive backup off does not delete files already in your Drive; remove them in Google Drive settings, Manage apps."),
            LegalItem("Delete all my data", "Settings, Your data and about, Delete all my data removes everything the app has saved on the phone, after you type a word to confirm. It cannot remove a copy that Android or Google already holds, or a file you shared."),
            LegalItem("Default messaging app", "Zyke asks to be your default messaging app only when you tap \"Make Zyke my default\" in Settings, Messages. You can switch back at any time in Android settings. While Zyke is the default, RCS chats and group or picture messages (MMS) do not work in Zyke, and RCS works only in Google Messages."),
            LegalItem(
                "Zyke suite",
                "Phone, Contacts and Calendar are separate apps in this same install, each with its own icon that you can show " +
                    "or hide in Settings, Zyke suite, and each appearing only once it is finished. " +
                    "Each asks for its own permissions only the first time you open it, after a screen that says why " +
                    "(contacts, calendar, calls and your call log), reads and writes only the phone's own contacts, " +
                    "calendar and call log (including what your Google account has already synced to the phone), " +
                    "has no server and sends nothing anywhere."
            ),
            LegalItem("Demo mode", "Shows the app with sample data. It reads none of your messages and sends no requests for logos, prices or flights.")
        )
    )

    private val terms = LegalSection(
        id = "terms",
        title = "Terms of use",
        intro = "By installing or using ${LegalInfo.APP_NAME} you agree to these terms. They are written in plain language.",
        items = listOf(
            LegalItem("As is", "${LegalInfo.APP_NAME} is provided \"as is\", without a promise that it is correct, complete, always available or fit for a particular purpose."),
            LegalItem("Not advice", "The app is not financial, investment, legal or tax advice. Totals, budgets, forecasts and suggestions are aids, not recommendations."),
            LegalItem("Read from texts, so it can be wrong", "Amounts, balances, dates, categories, bills and flights are worked out from your SMS by rules. A text can be missing, late, forged or worded in a way the app does not understand. Check anything that matters against your bank or provider before you rely on it."),
            LegalItem("Features that send texts", "Sharing codes, checking a balance by SMS, refreshing balances before the digest and, if you make Zyke your default messaging app, the messages you write and the quick replies you send send real texts from your SIM. You use them at your own risk, and carrier charges apply."),
            LegalItem("Share codes only with people you trust", "A login code lets someone sign in to an account. Only add people you trust and only for accounts you have the right to share with them. You are responsible for what you share, and for following the rules of the services concerned."),
            LegalItem("Third-party services", "Logos, prices, flight and train status, Google sign-in, Google Drive and your mail provider (for bank alert emails) are other companies, and their own terms and privacy policies apply when you use those features. Their data can be late, wrong or stop without notice. Brand names and logos belong to their owners."),
            LegalItem("Your responsibility", "Keep your phone, screen lock, backup PIN and passphrase safe. A forgotten backup PIN or passphrase cannot be recovered by anyone."),
            LegalItem("Limit of liability", "To the extent the law allows, the publisher is not liable for any loss or damage that comes from using or not being able to use the app, including money lost, a missed payment, a wrong figure, an unwanted text or its cost. Nothing here limits any right you have by law that cannot be limited."),
            LegalItem("Changes", "These terms and this page may change. The date and version at the end say which text is current; using the app after a change means you accept it.")
        )
    )

    private val age = LegalSection(
        id = "age",
        title = "Minimum age",
        intro = "${LegalInfo.APP_NAME} is for people ${LegalInfo.MINIMUM_AGE} and over. No data about children is collected on purpose, and the app asks for no age or date of birth."
    )

    private val refunds = LegalSection(
        id = "refunds",
        title = "Refunds",
        intro = "Zyke is free and has no purchases; there is nothing to refund."
    )

    private val contact: LegalSection
        get() = LegalSection(
            id = "contact",
            title = "Contact and business details",
            intro = "Published by ${LegalInfo.OPERATOR_NAME}.",
            items = buildList {
                if (LegalInfo.OPERATOR_ADDRESS.isNotBlank()) add(LegalItem("Address", LegalInfo.OPERATOR_ADDRESS))
                add(LegalItem("Email", LegalInfo.CONTACT_EMAIL))
                add(LegalItem("Privacy questions and requests", "Because the app keeps your data on your phone, the publisher holds none of it and has nothing to look up or delete on a server. Email this address with any question, or to report a security problem; please do not include message text."))
                add(LegalItem("This text", "Version ${LegalInfo.TEXT_VERSION}, last updated ${LegalInfo.LAST_UPDATED}."))
            }
        )

    /** The sections in the order the page shows them. */
    val sections: List<LegalSection>
        get() = listOf(onPhone, leaves, permissionsSection, control, terms, age, refunds, contact)

    val lastUpdatedLine: String get() = "Version ${LegalInfo.TEXT_VERSION}, last updated ${LegalInfo.LAST_UPDATED}"

    /** All the words of the page as one string, for tests and for anything that needs to search it. */
    fun fullText(): String = buildString {
        append(TITLE).append('\n').append(lastUpdatedLine).append('\n')
        sections.forEach { section ->
            append(section.title).append('\n').append(section.intro).append('\n')
            section.items.forEach { item -> item.heading?.let { append(it).append('\n') }; append(item.body).append('\n') }
        }
    }
}
