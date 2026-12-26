# ERA setup (Capacitor)
- Java files: android/app/src/main/java/com/era/assistant/  (package apne app ke mutabiq badlein)
- AndroidManifest.xml: android/app/src/main/  (apni purani entries merge karein)
- era_accessibility.xml: android/app/src/main/res/xml/
- eraBridge.ts: src/
- Phir: npm run build && npx cap sync android

## UI mein istemal
    const era = useEraMessaging();
    era.startMessage("Ali", "sms", "Assalam o alaikum");
    // era.pending?.matches ki list dikhayein, tap par era.selectContact(c)
    // era.status aur era.inbox dashboard par dikhayein
    // Purana selectedContact / pendingAction state hata dein
