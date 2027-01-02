# Kalendarium

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![FOSS](https://img.shields.io/badge/FOSS-100%25-brightgreen.svg)](LICENSE)
[![No Trackers](https://img.shields.io/badge/Trackers-0-green.svg)](PRIVACY_POLICY.md)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-tukori-FFDD00?logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/tukori)

**Kalendarium** ist eine 100 % quelloffene, datenschutzfreundliche und trackerfreie Android-Kalender-App im klaren, minimalistischen Design. Sie unterstützt **DAVx⁵** / Android-Systemkalender, direkte **CalDAV**-Server (HTTPS) sowie rein lokale Offline-Kalender – vorbereitet für **Google Play** und **GitHub Releases**.

![Kalendarium Banner](fastlane/metadata/android/de-DE/images/featureGraphic.png)

---

## Funktionen

- **Dynamisches App-Icon (1–31):** Behält das Kalendarium-Logo im Vordergrund und zeigt dahinter automatisch den aktuellen Tag des Monats (inkl. Android 13+ Material-You-Monochrome-Icons; in den Einstellungen umschaltbar).
- **Übersichtliche Ansichten:** Agenda-, Jahres-, Monats- (Split-Modus & Vollbild-Raster), wischbare **7-Tage-Wochenansicht** sowie 24-Stunden-Tageszeitachse mit Überlappungs-Layout.
- **Zweispaltiges Tablet- & Foldable-Layout:** Ab 600 dp ersetzt eine seitliche `NavigationRail` die untere Leiste; ab 840 dp erscheinen Monatsraster und Tagesliste bzw. Termindetails direkt nebeneinander, Agenda & Tag erhalten eine Mini-Monat-Seitenleiste und die Jahresansicht nutzt 4 Spalten.
- **Drag & Drop in Tag & Woche:** Termine in der Tages- und Wochenansicht gedrückt halten und im 15-Minuten-Raster (in der Woche auch zwischen Tagen) mit haptischem Feedback verschieben.
- **Lokale Erinnerungen & Schlummern:** Zuverlässige lokale Termin-Erinnerungen (inkl. Schlummern +15 Min. / +1 Std., `VALARM`-Sync und `CalendarContract.Reminders`) über `AlarmManager` ohne die eingeschränkte Berechtigung `SCHEDULE_EXACT_ALARM`. Automatische Wiederherstellung nach Geräteneustart.
- **Homescreen-Widgets:** Kompaktes Tages-Widget (*Kalendarium Heute*) und Agenda-Widget (*Kalendarium Agenda*) direkt auf dem Startbildschirm.
- **Offline-Feiertage (D/A/CH):** Gesetzliche Feiertage für Deutschland (bundesweit sowie alle 16 Bundesländer), Österreich und die Schweiz – 100 % lokal berechnet.
- **Erweiterte Wiederholungsregeln:** Nie, täglich, **werktags (Mo–Fr)** (`BYDAY`), wöchentlich, **alle 2 Wochen** (`INTERVAL=2`), monatlich oder jährlich – unbegrenzt, **bis Datum** (`UNTIL`) oder nach **Anzahl** (`COUNT`), inkl. Löschen einzelner Serientermine (`EXDATE`).
- **Offline-Backup & `.ics`:** Lokaler JSON-Export & -Import aller lokalen Kalender, Termine und Einstellungen (ohne Zugangsdaten) sowie `.ics`-Import und -Export.
- **Duplizieren, Teilen & klickbare Inhalte:** Termine mit einem Tipp duplizieren oder teilen (`ACTION_SEND`). Orte öffnen die Karten-App (`geo:`), Weblinks und Telefonnummern in Notizen sind direkt antippbar.
- **Automatische CalDAV-Hintergrund-Synchronisation:** Konfigurierbares Sync-Intervall (*Aus*, *1 Std.*, *3 Std.*, *6 Std.*, *24 Std.*) via `WorkManager` nur bei bestehender Netzwerkverbindung.
- **Zweisprachig (Deutsch & Englisch):** Vollständig lokalisiert in Deutsch und Englisch inkl. Datums-, Wochentags- und Feiertagsnamen.
- **Dunkel- & Hellmodus:** Ruhiges, kontrastreiches Design mit automatischer Systemanpassung oder fester Auswahl.
- **Native DAVx⁵- & Systemkalender-Integration:** Vollständiges Lesen, Erstellen, Bearbeiten und Löschen über Android `CalendarContract`.
- **Optionale direkte CalDAV-Anbindung (RFC 4791):** Kompatibel mit Nextcloud, Radicale, Baïkal, Mailbox.org, Posteo, Fastmail und weiteren Standard-Servern.
- **Sicherheit & Datenschutz by Design:**
  - Strikte HTTPS-Pflicht (inkl. Unterstützung für benutzerdefinierte CA-Zertifikate bei selbst gehosteten Servern).
  - Schutz gegen Weiterleitungen auf fremde Domains und HTTPS-Downgrades.
  - Hardwaregestützte Verschlüsselung gespeicherter CalDAV-Zugangsdaten über den **Android Keystore (AES-256-GCM)**.
  - Lokale Datenbanken und Einstellungen sind explizit von Cloud-Backups und Geräte-Transfers ausgeschlossen.
  - Vollständige Datenschutzerklärung unter [PRIVACY_POLICY.md](PRIVACY_POLICY.md) und direkt in den App-Einstellungen abrufbar.
- **Smarte Offline-Terminerkennung:** Text im Browser oder in E-Mails markieren und über **„Als Termin vorschlagen“** direkt übernehmen – 100 % lokal ohne Cloud oder KI.
- **0 % Tracker, 0 % Werbung, 0 % Telemetrie:** Ausschließlich quelloffene Apache-2.0-Bibliotheken (AndroidX, Jetpack Compose, Room, DataStore, WorkManager, OkHttp) und lokal gebündelte Open-Source-Schriften (*Inter* & *JetBrains Mono*, SIL OFL 1.1).

---

## Berechtigungen (transparent & minimal)

| Berechtigung | Zweck |
| :--- | :--- |
| `READ_CALENDAR` / `WRITE_CALENDAR` | Optional für DAVx⁵- und Android-Systemkalender |
| `POST_NOTIFICATIONS` | Optional ab Android 13 für lokale Termin-Erinnerungen |
| `RECEIVE_BOOT_COMPLETED` | Plant gespeicherte Erinnerungen nach einem Geräteneustart neu |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Nur bei aktivierter direkter CalDAV-Synchronisation (HTTPS) |

Es werden keine Tracking-, Standort-, Kontakt- oder Speicher-Berechtigungen angefordert.

---

## Google Play & Release-Pipeline

- **Paket-ID (`applicationId`):** `de.kalendarium.app`
- **Datenschutzerklärung:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md) (zweisprachig DE/EN, direkt für die Google Play Console verlinkbar)
- **Store-Metadaten:** unter `fastlane/metadata/android/` (`de-DE` & `en-US`, inkl. Icon, Feature-Grafik, aktuellen Phone-Screenshots im Dunkel- & Hellmodus, 10-Zoll-Tablet-Screenshots und Play-konformen Changelogs ≤ 500 Zeichen)
- **Optimierter Release-Build:** R8-Minifizierung (`isMinifyEnabled = true`) & Resource Shrinking (`isShrinkResources = true`) inkl. `mapping.txt` für die Play Console

---

## Bauen & Testen

### Voraussetzungen
- Android SDK (API 37)
- JDK 21

### Lokal bauen & testen
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:bundleRelease
```

### GitHub Actions (Google Play AAB & GitHub Release)
Der Workflow `.github/workflows/android-release.yml` führt bei jedem Push Unit-Tests aus, baut Debug-APKs sowie – sobald `KEYSTORE_BASE64`, `STORE_PASSWORD` und `KEY_PASSWORD` als Repository-Secrets hinterlegt sind – die signierte **Release-APK**, das **Google Play App Bundle (`.aab`)** und das **R8-Mapping (`mapping.txt`)**. Bei einem Git-Tag (z. B. `v1.0.0`) wird automatisch ein GitHub Release erstellt.

---

## Unterstützen

Kalendarium ist kostenlos, werbefrei und Open Source – ohne In-App-Käufe und ohne Abo. Wenn dir die App im Alltag hilft, kannst du das Projekt über GitHub unterstützen:

[☕ Buy Me a Coffee (buymeacoffee.com/tukori)](https://buymeacoffee.com/tukori)

---

## Lizenz

Veröffentlicht unter der **GNU General Public License v3.0 (GPL-3.0-or-later)** – siehe [LICENSE](LICENSE).
