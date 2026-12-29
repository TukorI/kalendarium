# Kalendarium

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![No Trackers](https://img.shields.io/badge/Trackers-0-green.svg)](https://reports.exodus-privacy.eu.org/)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-tukori-orange.svg)](https://buymeacoffee.com/tukori)

**Kalendarium** ist eine moderne, 100 % quelloffene und trackerfreie Android-Kalender-App im minimalistischen Stil (angelehnt an das dunkle Apple-Kalender-Design). Entwickelt für maximale Privatsphäre, native **DAVx⁵**-Kompatibilität sowie direkte **CalDAV**-Synchronisation.

Perfekt geeignet für **F-Droid** und **IzzyOnDroid**.

---

## ✨ Features

- 🌑 **Minimalistisches OLED-Dark-Design:** Klares, fokussiertes Interface mit Jahres-, Monats- (Split- & Vollansicht) und Tages-/Zeitachsen-Ansicht.
- 🔄 **Vollständige DAVx⁵- & Systemkalender-Integration:** Synchronisiert nahtlos über Android `CalendarContract`. Unterstützt das Anzeigen, Erstellen, Bearbeiten und Löschen von Terminen.
- 🌐 **Optionale direkte CalDAV-Anbindung:** Verbinde dich direkt mit Nextcloud, Radicale, Baïkal, Mailbox.org, Posteo, Fastmail & Co.
- 🔐 **Sicher & verschlüsselt:** CalDAV-Passwörter werden hardwaregestützt über den **Android Keystore (AES-GCM)** verschlüsselt.
- 🔎 **Smarte Offline-Terminerkennung:**
  - Text im Browser oder in der E-Mail markieren und direkt **„Als Termin vorschlagen“** wählen.
  - Erkennt deutsche Datumsformate (`14.01.2027`, `5. März um 14:30 Uhr`, `morgen`), Zeitspannen und Orte zu 100 % lokal ohne Cloud/KI.
  - `.ics`-Dateien und Android-Termin-Intents werden direkt im Editor vorausgefüllt.
- 📁 **Lokale Kalender & .ics:** Erstelle rein lokale Offline-Kalender und importiere/exportiere `.ics`-Dateien.
- 📅 **Kalenderwochen & Flexibilität:** ISO-8601-Kalenderwochen (KW), anpassbarer Wochenstart (Montag/Sonntag) und konfigurierbare Standard-Termindauer.
- 🛡️ **0 % Tracker, 0 % Werbung, 0 % Telemetrie:** Keine Google Play Services, kein Firebase, keine externen Analyse-SDKs.

---

## ☕ Projekt unterstützen

Wenn dir Kalendarium gefällt, kannst du die Weiterentwicklung gerne unterstützen:
👉 **[Buy Me a Coffee: buymeacoffee.com/tukori](https://buymeacoffee.com/tukori)**

---

## 🛠️ Bauen & Entwicklung

### Voraussetzungen
- Android SDK (API 37)
- JDK 17 oder 21

### Debug APK lokal bauen
```bash
./gradlew assembleDebug
```
Die erstellte APK liegt unter `app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions
Das Repository enthält einen vorgefertigten GitHub-Actions-Workflow (`.github/workflows/android-release.yml`):
- **Debug-APK:** Wird bei jedem Push und manuell gebaut und steht im Reiter **Actions** unter **Artifacts** sofort zum Download bereit.
- **Release-APK:** Sobald du ein Tag (z. B. `v1.0.0`) pushst und deine Keystore-Secrets hinterlegt hast, wird automatisch ein GitHub Release mit der signierten APK erstellt (optimal für IzzyOnDroid).

---

## 📄 Lizenz

Dieses Projekt ist unter der **GNU General Public License v3.0 (GPL-3.0-or-later)** lizenziert – siehe die [LICENSE](LICENSE) Datei für Details.
