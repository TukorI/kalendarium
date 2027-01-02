# Datenschutzerklärung / Privacy Policy — Kalendarium

*Stand / Effective date: 2027-01-01*  
*App / Package ID:* `de.kalendarium.app`

---

## Deutsch

### 1. Grundsatz: Keine Datenerhebung
**Kalendarium** erhebt, speichert, überträgt oder verkauft **keine personenbezogenen Daten** an den Entwickler oder an Dritte.  
Die App enthält **keine Werbung**, **keine Analyse- oder Tracking-SDKs** und **keine Telemetrie**.

### 2. Lokale Speicherung auf deinem Gerät
Alle lokal angelegten Kalender, Termine, Erinnerungen und App-Einstellungen werden ausschließlich lokal auf deinem Gerät (in der privaten Room-SQLite-Datenbank und DataStore) gespeichert. Android Auto-Backup und Cloud-Transfers sind explizit deaktiviert (`android:allowBackup="false"`).

### 3. Optionale Synchronisation & Serververbindungen
- **DAVx⁵ / Android-Systemkalender:** Wenn du optional die Kalender-Berechtigung erteilst, liest und schreibt Kalendarium Termine ausschließlich lokal über das Android-System (`CalendarContract`).
- **Direktes CalDAV (optional):** Nur wenn du selbst ein CalDAV-Konto einrichtest, verbindet sich Kalendarium direkt und ausschließlich verschlüsselt über **HTTPS** mit dem von dir angegebenen CalDAV-Server. Deine Zugangsdaten werden auf deinem Gerät hardwaregestützt über den **Android Keystore (AES-256-GCM)** verschlüsselt gespeichert.
- **Offline-Backup & `.ics`-Export:** Exporte werden nur auf deine ausdrückliche Aktion hin über das Android Storage Access Framework erstellt und enthalten niemals Passwörter.

### 4. Verwendete Berechtigungen
| Berechtigung | Zweck | Pflicht? |
| :--- | :--- | :--- |
| `READ_CALENDAR` / `WRITE_CALENDAR` | Lesen & Bearbeiten von System- und DAVx⁵-Kalendern | Optional |
| `POST_NOTIFICATIONS` | Lokale Termin-Erinnerungen (ab Android 13) | Optional |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Nur für selbst konfigurierte HTTPS-CalDAV-Konten | Nur bei CalDAV |
| `RECEIVE_BOOT_COMPLETED` | Neuanlage lokaler Termin-Erinnerungen und des App-Icons nach Neustart | Automatisch (lokal) |

### 5. Datenlöschung
Da alle Daten ausschließlich auf deinem Gerät gespeichert werden, kannst du einzelne Kalender/Termine jederzeit in der App entfernen oder alle lokalen Daten durch Deinstallation der App vollständig löschen.

### 6. Kontakt
Bei Fragen zum Datenschutz wende dich bitte über die auf der Google-Play-Store-Seite angegebene Entwickler-E-Mail-Adresse an uns.

---

## English

### 1. Summary: Zero Data Collection
**Kalendarium** does **not** collect, store, transmit, or sell any personal data to the developer or any third party.  
The app contains **no ads**, **no analytics or tracking SDKs**, and **no telemetry**.

### 2. Local On-Device Storage
All locally created calendars, events, reminders, and app preferences remain strictly on your device (in private Room SQLite storage and DataStore). Cloud auto-backup and device transfer are explicitly disabled (`android:allowBackup="false"`).

### 3. Optional Synchronization & Network Connections
- **DAVx⁵ / Android System Calendars:** If you optionally grant calendar permissions, Kalendarium reads and writes events locally via Android's `CalendarContract`.
- **Direct CalDAV (optional):** Only if you manually add a CalDAV account does Kalendarium communicate directly over encrypted **HTTPS** with the server you specify. Stored credentials are encrypted locally using the hardware-backed **Android Keystore (AES-256-GCM)**.
- **Offline Backup & `.ics` Export:** Files are only written when you explicitly choose a destination via Android's Storage Access Framework and never include passwords.

### 4. Permissions Used
| Permission | Purpose | Required? |
| :--- | :--- | :--- |
| `READ_CALENDAR` / `WRITE_CALENDAR` | Read & edit Android system / DAVx⁵ calendars | Optional |
| `POST_NOTIFICATIONS` | Display local event reminder notifications (Android 13+) | Optional |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Only used for user-configured HTTPS CalDAV accounts | CalDAV only |
| `RECEIVE_BOOT_COMPLETED` | Reschedule local reminders and dynamic app icon after reboot | Automatic (local) |

### 5. Data Deletion
Because all data is stored solely on your device, you can delete individual calendars/events inside the app at any time or permanently erase all local data by uninstalling the app.

### 6. Contact
If you have any privacy questions, please contact us via the developer email address listed on the Google Play Store listing.
