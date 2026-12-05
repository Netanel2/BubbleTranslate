# BubbleTranslate (experimental Android v0.1)

User-controlled translation overlays for visible WhatsApp and WhatsApp Business messages. Choose the target language (Hebrew by default), enable accessibility service in Android settings, open a conversation and tap the movable bubble. Tap again to show original. Long press opens settings.

Google ML Kit identifies and translates text on device; first use downloads models. No custom backend, chat logging, account access or automated sending. The service only processes message nodes in the active WhatsApp window when enabled. Translation cache is temporary in memory.

Prototype limitations: WhatsApp may expose different resource IDs; overlay alignment and dark mode must be tested on real devices. Some translations may be truncated to fit. Sideloaded apps may be restricted from enabling accessibility on some Android versions. Never disable security protection to install an unknown app. This debug APK is for personal testing, not production. Repeated CI builds may use different debug signing keys. Translations via Google Translate (ML Kit).

## Build/download
Open Actions → Build Android APK → successful run → Artifacts → BubbleTranslate-APK. Extract ZIP and open BubbleTranslate.apk on Android. Only install builds you trust.
