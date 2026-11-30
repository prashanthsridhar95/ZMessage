# Legal notes: what is covered and what is not

**This is not legal advice, and nothing here claims that Zyke Message complies with any law.** The in-app text (Settings, Privacy and terms) and these notes were written by the developers and an AI assistant from what the code does. **Have a lawyer review the text, the operator details and the distribution plan before any public release** (any store, website download, or distribution beyond people who know the developer).

## Where things live

| What | Where |
|---|---|
| Plain-language privacy, permissions and terms shown in the app | `LegalText` (`:domain`), drawn by `LegalPages.kt`; Settings, This app, Privacy and terms |
| Operator name, contact, minimum age, text version and date | `LegalInfo` (`:domain`), one place |
| Third-party libraries, font, icons, services and their licences | `OpenSourceNotices` (`:domain`); Settings, This app, Open-source licences; `NOTICE` at the repository root (generated from the same list) |
| Technical data inventory and threat model | [PRIVACY.md](PRIVACY.md), [../SECURITY.md](../SECURITY.md) |
| Tests that keep the words honest | `LegalTextTest`, `OpenSourceNoticesTest` (`:domain`), `LegalPolicyTest` and `AccessibilityPolicyTest` (`:app`) |

When the text changes in meaning, bump `LegalInfo.TEXT_VERSION` and `LAST_UPDATED`, and update PRIVACY.md.

## Decisions the owner must make

1. **Licence of the code.** The repository has no LICENSE file. Choosing one (MIT, Apache 2.0, GPL, proprietary, ...) is the owner's; nothing here picks it. `NOTICE` lists only third-party items.
2. **Exact operator name and address.** `LegalInfo.OPERATOR_NAME` is "Prashanth Sridhar" (the repository owner) and `OPERATOR_ADDRESS` is empty, so the page shows no address. Both carry a `TODO(owner)`. A real legal name, a postal address, and whether to publish them is a legal question for the owner and a lawyer.
3. **Governing law and where disputes are heard.** Not stated in the terms. A lawyer should decide.
4. **Distribution.** See Play Store below.

## Checklist items

| Item | Status |
|---|---|
| Privacy notice | In the app and in PRIVACY.md. Describes data, hosts, permissions, control. Not reviewed by a lawyer |
| Live train status source | Opt-in and off by default, and it needs the person's own key: Live Train Status, Indian Rail API (`indianrailapi.com`), asked with the key the person gets from that service and pastes into Settings. **The provider's terms of use, pricing, free-tier limits, whether automated or in-app use is allowed, and the current address, HTTPS support and response codes are UNVERIFIED: the build environment cannot reach it, and the app was written from the provider's documentation page (its example reply is dated 2018). The person (and the owner before a public release) must read the provider's terms and pricing; this project has no agreement with it and does not claim any limit.** Sent: a train number, the run's start date and the person's own key, over HTTPS only (no fallback to http). The key stays on the phone (`train_key_device`, left out of backups). Listed in `OpenSourceNotices` and `LegalText`; if the owner prefers, remove the switch or point `TrainFetcher` at a licensed source (one host, one file) |
| Spending places (location) | Opt-in and off by default; offered once at first run (fresh install) or once after an update, as a page with Turn on / Not now, never in Demo mode, and never switched on without the person's own tap on the consent page; with a one-time explanation and a calm two-step permission flow. Described in `LegalText` (permissions, "Spending places", "Map pictures") and PRIVACY.md. Location of a person is personal data in most regimes and background location is a restricted permission on Google Play (a declaration and a video are required); this build is for direct installs. The OpenStreetMap tile usage policy (a descriptive User-Agent, caching, attribution "© OpenStreetMap contributors", no heavy use) is followed on paper only: **the tile fetch was never run against the live server**, and the attribution is text, not a link, because a link would open a web page (another host). Data is under the ODbL. Not reviewed by a lawyer |
| Bank alert emails (reading the person's mailbox) | Opt-in and off by default, one-time explanation, read-only IMAP over TLS to four fixed provider hosts (`imap.gmail.com`, `outlook.office365.com`, `imap.mail.yahoo.com`, `imap.mail.me.com`) with an app password the person makes; only fixed bank addresses are read; parsed fields and a masked snippet are kept on the phone, never the email. Described in `LegalText` ("What stays on your phone", "What leaves the phone"), PRIVACY.md and SECURITY.md. **Unverified and to be checked before any public release:** (a) each provider's terms on third-party IMAP access with an app password, and whether Gmail, Outlook (Microsoft has been ending password sign-in for some accounts), Yahoo and iCloud still allow it (there is no agreement between this project and any of them); (b) `ImapClient` has never been run against a real server; (c) the bank sender addresses other than the HDFC ones the owner reported are written from memory (`EmailAlertSenders`, marked unverified) and the email wordings are first guesses; (d) an app password reaches the whole mailbox, which a lawyer may want worded more strongly; (e) reading emails that name other people (a UPI payer's name) is personal data of third parties in some regimes, though it stays on the phone. Banks' names and the "HDFC Bank" label are trademarks of their owners, shown only to name the sender. Listed in `OpenSourceNotices` (as a service) and NOTICE. Not reviewed by a lawyer |
| Default messaging app | Opt-in, never requested automatically; the system's own dialog asks. Adds `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`, `WRITE_SMS` (text version 6; explained in `LegalText`, PRIVACY.md, SECURITY.md). **Unverified:** (a) Google Play restricts SMS permissions to the default handler, so this build is for direct installs like the SMS features above; (b) whether `WRITE_SMS` must be declared for the SMS role on every Android version (declared as other default apps do; `tools:ignore="ProtectedPermissions"`); (c) behaviour on a real phone, carriers and dual-SIM; (d) premium-SMS and short-code charges are the carrier's. The page states plainly that RCS and picture or group messages do not work in Zyke while it is the default. Not reviewed by a lawyer |
| Terms of use | In the app: as is, not advice, may be wrong, SMS features at own risk and carrier charges, share codes only with people you trust, third-party terms, limit of liability, changes. Not reviewed by a lawyer; limits of liability are not always enforceable |
| Minimum age | 18 and over, stated; the app asks for no age. No data about children is collected on purpose. The app has no age check |
| Consent at the point of use | "See what is sent" next to code sharing and balance check; one line with a link on the first-run Welcome screen ("By continuing you agree to the Terms and Privacy"), not a blocking screen. Android's own permission prompts are the consent for each permission. Whether a click-through is enough in a given country is a legal question |
| Data subject rights (access, deletion) | The app keeps the person's data on their phone; Export and Delete all my data are in Settings. The publisher holds no copy, so there is nothing to look up. Copies in Google Drive or Android Auto Backup are the person's own Google account |
| Card network and bank marks | The Visa, Mastercard, American Express, RuPay and Diners Club marks on a card's picture are simple vector drawings made for this app (`res/drawable/network_*.xml`), not the owners' artwork, and nothing is fetched for them. Bank logos come from the same cached, opt-in logo pipeline as the Accounts tab, or the built-in marks. All of these are trademarks of their owners, shown only so the person can tell which card is which; there is no affiliation with or endorsement by any of them. Whether the simplified drawings are acceptable under each owner's brand rules is **unverified**: if an owner objects, delete its drawable and the card shows no mark. Listed in `OpenSourceNotices` and NOTICE |
| Logos from the app's own list | Each logo in `known_logos.json` is a picture on someone else's website, loaded from the address the list gives, and belongs to its owner (trademark and copyright are not cleared by the app: it hot-links, stores a small copy on the person's phone only, and shows it to identify the payee). Entries are the developer's to check before they go in (the person's exported list is unverified input: a name, an address, nothing else). The request reveals the phone's address and which brand's logo is asked for to that site; stated on the page and in PRIVACY.md. Not reviewed by a lawyer |
| Open-source notices | Licences page and NOTICE. Licence names are to our best knowledge; the projects' own licence files win. The Google Play services licence and the Material Icons attribution should be confirmed |
| Cookies | Not applicable. The app has no website and sets no cookies, so there is no cookie banner or policy. One exception is described in the page: the in-app Google Images page (only when the person taps "From the web") is Google's page, which may use its own cookies |
| Refunds | Not applicable: free, no purchases. Stated on the page |
| Fake or bought reviews | Not applicable: the app collects and shows no reviews |
| Email unsubscribe | Not applicable: the app sends no email and has no mailing list |
| Advertising, analytics, tracking | None. No ad SDK, no analytics, no crash reporter |
| Accounts | None. Google sign-in is used only if the person turns on Drive backup |
| Accessibility | Pass done by reading the code, not with TalkBack on a device: see the commit and `AccessibilityPolicyTest`. Not a conformance claim for any standard |

## On-device AI (Gemini Nano)

- The app uses `com.google.mlkit:genai-prompt`, which is governed by the ML Kit Terms of Service and the *ML Kit GenAI API Additional Terms of Service*; those terms put responsibility for the safety of the app's use of generated text on the developer. Not read in full by the authors; **unverified** and not reviewed by a lawyer.
- Gemini Nano is Google's model, fetched by Google's AI Core service, not by this app. The in-app page and `docs/PRIVACY.md` say so.
- The owner must check, before a public release, whether ML Kit GenAI's terms and Google Play's policies for generative-AI features (labelling, reporting of harmful output) apply to this app, and whether the plain-language text in `LegalText` is enough. Output is limited to numbers and short sentences the app verifies, and no free-form chat is offered other than the "Try it" test box on the settings page.

## Play Store specifics

`READ_SMS`, `RECEIVE_SMS` and `SEND_SMS` are *restricted permissions* on Google Play. An app may use them only if it is the phone's default SMS handler or meets a narrow listed exception, and must pass a permissions declaration review. A finance app that reads the inbox (SMS and MMS) and sends texts (code sharing, balance check) is unlikely to qualify as it stands. Treat this app as **sideload only** (direct install, GitHub releases). A Play build would need a different feature set (no `SEND_SMS`, and a review of `READ_SMS`), a privacy policy URL hosted on the web, and a Data safety form. None of that is done here.

## Not done

- No lawyer review; no claim of compliance with any law (India's DPDP Act, GDPR, the IT Act, RBI or TRAI rules, or any other).
- No privacy policy hosted on a web page (only the in-app text and this repository).
- No data-protection impact assessment, records of processing, or breach procedure.
- Sending an SMS to a third party (code sharing) may have consent and telecom-rule consequences for the person who adds the contact; the terms ask the person to share only with people they trust and have the right to share with, but this is not a legal clearance.
