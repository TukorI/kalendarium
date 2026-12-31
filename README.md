# Kalendarium

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![FOSS](https://img.shields.io/badge/FOSS-100%25-brightgreen.svg)](LICENSE)
[![No Trackers](https://img.shields.io/badge/Trackers-0-green.svg)](https://reports.exodus-privacy.eu.org/)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-tukori-FFDD00?logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/tukori)

**Kalendarium** ist eine 100 % quelloffene, datenschutzfreundliche und trackerfreie Android-Kalender-App im klaren, minimalistischen Design. Sie unterstützt **DAVx⁵** / Android-Systemkalender, direkte **CalDAV**-Server (HTTPS) sowie rein lokale Offline-Kalender – vorbereitet für **F-Droid** und **IzzyOnDroid**.

![Kalendarium Banner](fastlane/metadata/android/de-DE/images/featureGraphic.png)

## Vorschau / Screenshots

| Monatsansicht | Tagesansicht | Jahresübersicht | Einstellungen |
| :---: | :---: | :---: | :---: |
| ![Screenshot 1](fastlane/metadata/android/de-DE/images/phoneScreenshots/1.png) | ![Screenshot 2](fastlane/metadata/android/de-DE/images/phoneScreenshots/2.png) | ![Screenshot 3](fastlane/metadata/android/de-DE/images/phoneScreenshots/3.png) | ![Screenshot 4](fastlane/metadata/android/de-DE/images/phoneScreenshots/4.png) |

*(Alle Store-Grafiken liegen unter `fastlane/metadata/android/de-DE/images/` und `fastlane/metadata/android/en-US/images/`.)*

---

## Funktionen

- **Übersichtliche Ansichten:** Jahresübersicht, Monatsansicht (Split-Modus mit Tagesagenda & Vollbild-Raster), wischbare **7-Tage-Wochenansicht** sowie 24-Stunden-Tageszeitachse mit Überlappungs-Layout.
- **Drag & Drop zum schnellen Verschieben:** Termine in der Tageszeitachse gedrückt halten und vertikal im 15-Minuten-Raster mit haptischem Feedback und Live-Zeitanzeige verschieben.
- **Lokale Erinnerungen & Benachrichtigungen:** Zuverlässige lokale Termin-Erinnerungen (inkl. `VALARM`-Synchronisation über `.ics`/CalDAV und `CalendarContract.Reminders`) über `AlarmManager` ohne die eingeschränkte Berechtigung `SCHEDULE_EXACT_ALARM`. Automatische Wiederherstellung nach Geräteneustart.
- **Homescreen-Widgets:** Kompaktes Tages-Widget (*Kalendarium Heute*) und Agenda-Widget (*Kalendarium Agenda*) mit deinen nächsten Terminen direkt auf dem Startbildschirm.
- **Offline-Feiertage (D/A/CH):** Gesetzliche Feiertage für Deutschland (bundesweit sowie alle 16 Bundesländer), Österreich und die Schweiz – 100 % lokal über den Gaußschen Osteralgorithmus berechnet, ganz ohne Internetverbindung.
- **Erweiterte Wiederholungsregeln:** Nie, täglich, **werktags (Mo–Fr)** (`BYDAY`), wöchentlich, **alle 2 Wochen** (`INTERVAL=2`), monatlich oder jährlich – wahlweise unbegrenzt, **bis Datum** (`UNTIL`) oder nach **Anzahl** (`COUNT`).
- **Duplizieren, Teilen & klickbare Inhalte:** Termine mit einem Tipp duplizieren oder teilen (`ACTION_SEND`). Orte öffnen die Karten-App (`geo:`), Weblinks und Telefonnummern in Notizen sind direkt antippbar.
- **Automatische CalDAV-Hintergrund-Synchronisation:** Konfigurierbares Sync-Intervall (*Aus*, *1 Std.*, *3 Std.*, *6 Std.*, *24 Std.*) via `WorkManager` nur bei bestehender Netzwerkverbindung.
- **Zweisprachig (Deutsch & Englisch):** Vollständig lokalisiert in Deutsch und Englisch inkl. Datums-, Wochentags- und Feiertagsnamen.
- **Dunkel- & Hellmodus:** Ruhiges, kontrastreiches Design mit automatischer Systemanpassung oder fester Auswahl.
- **Native DAVx⁵- & Systemkalender-Integration:** Vollständiges Lesen, Erstellen, Bearbeiten und Löschen über Android `CalendarContract`.
- **Optionale direkte CalDAV-Anbindung (RFC 4791):** Kompatibel mit Nextcloud, Radicale, Baïkal, Mailbox.org, Posteo, Fastmail und weiteren Standard-Servern.
- **Sicherheit by Design:**
  - Strikte HTTPS-Pflicht (inkl. Unterstützung für benutzerdefinierte CA-Zertifikate bei selbst gehosteten Servern).
  - Schutz gegen Weiterleitungen auf fremde Domains und HTTPS-Downgrades.
  - Hardwaregestützte Verschlüsselung gespeicherter CalDAV-Zugangsdaten über den **Android Keystore (AES-256-GCM)**.
  - Lokale Datenbanken und Einstellungen sind explizit von Cloud-Backups und Geräte-Transfers ausgeschlossen.
- **Smarte Offline-Terminerkennung:**
  - Text im Browser oder in E-Mails markieren und über **„Als Termin vorschlagen“** direkt in den Editor übernehmen.
  - Erkennt Datums- und Zeitformate sowie Orte zu 100 % lokal ohne Cloud oder KI.
  - Öffnet `.ics`-Dateien und Android-Termin-Intents direkt als vorausgefüllten Entwurf.
- **Geburtstage & `.ics`:** Jährliche Geburtstage mit automatischer Altersberechnung, ISO-8601-Kalenderwochen (KW), flexibler Wochenstart (Montag/Sonntag) sowie `.ics`-Import und -Export.
- **0 % Tracker, 0 % Werbung, 0 % Telemetrie:** Ausschließlich quelloffene Apache-2.0-Bibliotheken (AndroidX, Jetpack Compose, Room, DataStore, WorkManager, OkHttp) und lokal gebündelte Open-Source-Schriften (*Inter* & *JetBrains Mono*, SIL OFL 1.1).

---

## Berechtigungen (transparent & minimal)

| Berechtigung | Zweck |
| :--- | :--- |
| `READ_CALENDAR` / `WRITE_CALENDAR` | Optional für DAVx⁵- und Android-Systemkalender |
| `POST_NOTIFICATIONS` | Optional ab Android 13 für lokale Termin-Erinnerungen |
| `RECEIVE_BOOT_COMPLETED` | Plant gespeicherte Erinnerungen nach einem Geräteneustart neu |
| `INTERNET` | Nur bei aktivierter direkter CalDAV-Synchronisation (HTTPS) |

Es werden keine Tracking-, Standort-, Kontakt- oder Speicher-Berechtigungen angefordert.

---

## F-Droid & IzzyOnDroid

Das Repository erfüllt alle Anforderungen für **F-Droid** und **IzzyOnDroid**:
- **Paket-ID (`applicationId`):** `de.kalendarium.app`
- Vollständige **Fastlane-Metadaten** unter `fastlane/metadata/android/` (`de-DE` & `en-US`, inkl. Icon, Feature-Grafik, Screenshots und Changelogs).
- `dependenciesInfo { includeInApk = false; includeInBundle = false }` deaktiviert proprietäre Play-Metadaten für reproduzierbare Builds.
- Keine proprietären Plugins, keine binären Blobs, keine Google Play Services.

---

## Bauen & Testen

### Voraussetzungen
- Android SDK (API 37)
- JDK 21

### Lokal bauen & testen
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

### GitHub Actions (Release für IzzyOnDroid)
Der Workflow `.github/workflows/android-release.yml` führt bei jedem Push Unit-Tests aus, baut Debug-APKs und erstellt bei einem Git-Tag (z. B. `v1.0.0`) automatisch ein GitHub Release mit der offiziell signierten Release-APK (dafür müssen `KEYSTORE_BASE64`, `STORE_PASSWORD` und `KEY_PASSWORD` als Repository-Secrets hinterlegt sein).

---

## Unterstützen

Kalendarium ist kostenlos, werbefrei und Open Source. Wenn dir die App im Alltag hilft, kannst du die Entwicklung freiwillig mit einem Kaffee unterstützen:

[☕ Buy Me a Coffee (buymeacoffee.com/tukori)](https://buymeacoffee.com/tukori)

---

## Lizenz

Veröffentlicht unter der **GNU General Public License v3.0 (GPL-3.0-or-later)** – siehe [LICENSE](LICENSE).
