# Kalendarium

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![FOSS](https://img.shields.io/badge/FOSS-100%25-brightgreen.svg)](LICENSE)
[![No Trackers](https://img.shields.io/badge/Trackers-0-green.svg)](https://reports.exodus-privacy.eu.org/)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-tukori-FFDD00?logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/tukori)

**Kalendarium** ist eine 100 % quelloffene, datenschutzfreundliche und trackerfreie Android-Kalender-App im klaren, minimalistischen Design. Sie unterstützt **DAVx⁵** / Android-Systemkalender, direkte **CalDAV**-Server (HTTPS) sowie rein lokale Offline-Kalender – vorbereitet für **F-Droid** und **IzzyOnDroid**.

---

## Funktionen

- **Übersichtliche Ansichten:** Jahresübersicht, Monatsansicht (Split-Modus mit Tagesagenda & Vollbild-Raster) sowie 24-Stunden-Tageszeitachse mit Überlappungs-Layout.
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
  - Erkennt deutsche Datums- und Zeitformate sowie Orte zu 100 % lokal ohne Cloud oder KI.
  - Öffnet `.ics`-Dateien und Android-Termin-Intents direkt als vorausgefüllten Entwurf.
- **Geburtstage & Wiederkehrende Termine:** Jährliche Geburtstage mit automatischer Altersberechnung, ISO-8601-Kalenderwochen (KW), flexibler Wochenstart (Montag/Sonntag) sowie `.ics`-Import und -Export.
- **0 % Tracker, 0 % Werbung, 0 % Telemetrie:** Ausschließlich quelloffene Apache-2.0-Bibliotheken (AndroidX, Jetpack Compose, Room, DataStore, OkHttp) und lokal gebündelte Open-Source-Schriften (*Inter* & *JetBrains Mono*, SIL OFL 1.1).

---

## F-Droid & IzzyOnDroid

Das Repository erfüllt alle Anforderungen für **F-Droid** und **IzzyOnDroid**:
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
Der Workflow `.github/workflows/android-release.yml` führt bei jedem Push Unit-Tests aus, baut Debug-APKs und erstellt bei einem Git-Tag (z. B. `v1.0.0`) automatisch ein GitHub Release mit signierter Release-APK (sofern `KEYSTORE_BASE64`, `STORE_PASSWORD` und `KEY_PASSWORD` als Repository-Secrets hinterlegt sind).

---

## Unterstützen

Kalendarium ist kostenlos, werbefrei und Open Source. Wenn dir die App im Alltag hilft, kannst du die Entwicklung freiwillig mit einem Kaffee unterstützen:

[☕ Buy Me a Coffee (buymeacoffee.com/tukori)](https://buymeacoffee.com/tukori)

---

## Lizenz

Veröffentlicht unter der **GNU General Public License v3.0 (GPL-3.0-or-later)** – siehe [LICENSE](LICENSE).
