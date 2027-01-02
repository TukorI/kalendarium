package com.example.data.backup

import com.example.data.local.ThemePreference
import com.example.data.local.UserPreferences
import com.example.domain.CalDate
import com.example.domain.HolidayRegion
import java.util.UUID

data class BackupPreferences(
    val themePreference: String,
    val firstDayMonday: Boolean,
    val showWeekNumbers: Boolean,
    val defaultDurationMinutes: Int,
    val defaultReminderMinutes: Int?,
    val monthSplitMode: Boolean,
    val holidayRegion: String,
    val holidaysVisible: Boolean,
    val calDavSyncIntervalHours: Int,
    val dynamicAppIcon: Boolean = true
) {
    fun toUserPreferences(existingHiddenSystemIds: Set<Long>): UserPreferences {
        val theme = ThemePreference.entries.firstOrNull { it.name == themePreference }
            ?: ThemePreference.DARK
        val region = HolidayRegion.entries.firstOrNull { it.name == holidayRegion }
            ?: HolidayRegion.NONE
        val duration = defaultDurationMinutes.coerceIn(15, 240)
        val reminder = defaultReminderMinutes?.takeIf { it >= 0 }
        return UserPreferences(
            themePreference = theme,
            firstDayMonday = firstDayMonday,
            showWeekNumbers = showWeekNumbers,
            defaultDurationMinutes = duration,
            defaultReminderMinutes = reminder,
            monthSplitMode = monthSplitMode,
            hiddenSystemCalendarIds = existingHiddenSystemIds,
            holidayRegion = region,
            holidaysVisible = holidaysVisible,
            calDavSyncIntervalHours = calDavSyncIntervalHours.coerceIn(0, 168),
            dynamicAppIcon = dynamicAppIcon
        )
    }

    companion object {
        fun fromUserPreferences(prefs: UserPreferences): BackupPreferences = BackupPreferences(
            themePreference = prefs.themePreference.name,
            firstDayMonday = prefs.firstDayMonday,
            showWeekNumbers = prefs.showWeekNumbers,
            defaultDurationMinutes = prefs.defaultDurationMinutes,
            defaultReminderMinutes = prefs.defaultReminderMinutes,
            monthSplitMode = prefs.monthSplitMode,
            holidayRegion = prefs.holidayRegion.name,
            holidaysVisible = prefs.holidaysVisible,
            calDavSyncIntervalHours = prefs.calDavSyncIntervalHours,
            dynamicAppIcon = prefs.dynamicAppIcon
        )
    }
}

data class BackupEvent(
    val uid: String,
    val title: String,
    val location: String,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
    val recurrenceRule: String,
    val exDates: String,
    val reminderMinutes: Int?,
    val updatedAt: Long = 0L
)

data class BackupCalendar(
    val name: String,
    val colorHex: Long,
    val isVisible: Boolean,
    val events: List<BackupEvent>
)

data class BackupPayload(
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val preferences: BackupPreferences,
    val calendars: List<BackupCalendar>
) {
    companion object {
        const val CURRENT_VERSION = 1
        const val APP_IDENTIFIER = "Kalendarium"
    }
}

/**
 * Pure-Kotlin, dependency-free RFC 8259 JSON encoder and decoder for Kalendarium offline backups.
 * Never exports CalDAV passwords or account credentials.
 */
object OfflineBackupCodec {

    fun encode(payload: BackupPayload): String {
        val sb = StringBuilder(2048)
        sb.append("{\n")
        sb.append("  \"app\": ").append(jsonString(BackupPayload.APP_IDENTIFIER)).append(",\n")
        sb.append("  \"version\": ").append(payload.version).append(",\n")
        sb.append("  \"exportedAt\": ").append(payload.exportedAt).append(",\n")

        val p = payload.preferences
        sb.append("  \"preferences\": {\n")
        sb.append("    \"themePreference\": ").append(jsonString(p.themePreference)).append(",\n")
        sb.append("    \"firstDayMonday\": ").append(p.firstDayMonday).append(",\n")
        sb.append("    \"showWeekNumbers\": ").append(p.showWeekNumbers).append(",\n")
        sb.append("    \"defaultDurationMinutes\": ").append(p.defaultDurationMinutes).append(",\n")
        sb.append("    \"defaultReminderMinutes\": ").append(p.defaultReminderMinutes?.toString() ?: "null").append(",\n")
        sb.append("    \"monthSplitMode\": ").append(p.monthSplitMode).append(",\n")
        sb.append("    \"holidayRegion\": ").append(jsonString(p.holidayRegion)).append(",\n")
        sb.append("    \"holidaysVisible\": ").append(p.holidaysVisible).append(",\n")
        sb.append("    \"calDavSyncIntervalHours\": ").append(p.calDavSyncIntervalHours).append(",\n")
        sb.append("    \"dynamicAppIcon\": ").append(p.dynamicAppIcon).append("\n")
        sb.append("  },\n")

        sb.append("  \"calendars\": [\n")
        payload.calendars.forEachIndexed { calIdx, cal ->
            sb.append("    {\n")
            sb.append("      \"name\": ").append(jsonString(cal.name)).append(",\n")
            sb.append("      \"colorHex\": ").append(cal.colorHex).append(",\n")
            sb.append("      \"isVisible\": ").append(cal.isVisible).append(",\n")
            sb.append("      \"events\": [")
            if (cal.events.isNotEmpty()) sb.append("\n")
            cal.events.forEachIndexed { evIdx, ev ->
                sb.append("        {\n")
                sb.append("          \"uid\": ").append(jsonString(ev.uid)).append(",\n")
                sb.append("          \"title\": ").append(jsonString(ev.title)).append(",\n")
                sb.append("          \"location\": ").append(jsonString(ev.location)).append(",\n")
                sb.append("          \"description\": ").append(jsonString(ev.description)).append(",\n")
                sb.append("          \"startMillis\": ").append(ev.startMillis).append(",\n")
                sb.append("          \"endMillis\": ").append(ev.endMillis).append(",\n")
                sb.append("          \"isAllDay\": ").append(ev.isAllDay).append(",\n")
                sb.append("          \"recurrenceRule\": ").append(jsonString(ev.recurrenceRule)).append(",\n")
                sb.append("          \"exDates\": ").append(jsonString(ev.exDates)).append(",\n")
                sb.append("          \"reminderMinutes\": ").append(ev.reminderMinutes?.toString() ?: "null").append(",\n")
                sb.append("          \"updatedAt\": ").append(ev.updatedAt).append("\n")
                sb.append("        }")
                if (evIdx < cal.events.lastIndex) sb.append(",")
                sb.append("\n")
            }
            if (cal.events.isNotEmpty()) sb.append("      ")
            sb.append("]\n")
            sb.append("    }")
            if (calIdx < payload.calendars.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun decode(json: String): Result<BackupPayload> = runCatching {
        val en = CalDate.isEnglishLocale()
        val parser = JsonParser(json)
        val root = parser.parseValue() as? JsonObj
            ?: throw IllegalArgumentException(
                if (en) "Invalid backup file format." else "Ungültiges Backup-Dateiformat."
            )
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException(
                if (en) "Backup file contains trailing invalid data." else "Backup-Datei enthält ungültige Zusatzdaten."
            )
        }

        val appName = root.stringOrNull("app")
        if (appName != BackupPayload.APP_IDENTIFIER) {
            throw IllegalArgumentException(
                if (en) "This file is not a Kalendarium backup." else "Diese Datei ist kein Kalendarium-Backup."
            )
        }
        val version = root.intOrNull("version") ?: 0
        if (version != BackupPayload.CURRENT_VERSION) {
            throw IllegalArgumentException(
                if (en) "Unsupported backup version ($version)." else "Nicht unterstützte Backup-Version ($version)."
            )
        }

        val exportedAt = root.longOrNull("exportedAt") ?: System.currentTimeMillis()
        val prefsObj = root.objOrNull("preferences")
        val preferences = BackupPreferences(
            themePreference = prefsObj?.stringOrNull("themePreference") ?: ThemePreference.DARK.name,
            firstDayMonday = prefsObj?.boolOrNull("firstDayMonday") ?: true,
            showWeekNumbers = prefsObj?.boolOrNull("showWeekNumbers") ?: true,
            defaultDurationMinutes = (prefsObj?.intOrNull("defaultDurationMinutes") ?: 60).coerceIn(15, 240),
            defaultReminderMinutes = prefsObj?.intOrNull("defaultReminderMinutes")?.takeIf { it >= 0 },
            monthSplitMode = prefsObj?.boolOrNull("monthSplitMode") ?: true,
            holidayRegion = prefsObj?.stringOrNull("holidayRegion") ?: HolidayRegion.NONE.name,
            holidaysVisible = prefsObj?.boolOrNull("holidaysVisible") ?: true,
            calDavSyncIntervalHours = (prefsObj?.intOrNull("calDavSyncIntervalHours") ?: 0).coerceIn(0, 168),
            dynamicAppIcon = prefsObj?.boolOrNull("dynamicAppIcon") ?: true
        )

        val rawCalendars = root.arrayOrNull("calendars")
            ?: throw IllegalArgumentException(
                if (en) "Backup contains no calendar data." else "Backup enthält keine Kalenderdaten."
            )

        val calendars = rawCalendars.mapNotNull { item ->
            val calObj = item as? JsonObj ?: return@mapNotNull null
            val name = calObj.stringOrNull("name")?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val rawColor = calObj.longOrNull("colorHex") ?: 0xFF0A84FFL
            val colorHex = 0xFF000000L or (rawColor and 0x00FFFFFFL)
            val isVisible = calObj.boolOrNull("isVisible") ?: true
            val rawEvents = calObj.arrayOrNull("events").orEmpty()
            val events = rawEvents.mapNotNull { evItem ->
                val evObj = evItem as? JsonObj ?: return@mapNotNull null
                val startMillis = evObj.longOrNull("startMillis") ?: return@mapNotNull null
                val rawEndMillis = evObj.longOrNull("endMillis") ?: return@mapNotNull null
                val endMillis = if (rawEndMillis >= startMillis) rawEndMillis else startMillis + 3_600_000L
                val uid = evObj.stringOrNull("uid")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: UUID.randomUUID().toString()
                val title = evObj.stringOrNull("title")?.trim().orEmpty()
                    .ifBlank { if (en) "Untitled" else "Ohne Titel" }
                BackupEvent(
                    uid = uid,
                    title = title,
                    location = evObj.stringOrNull("location").orEmpty(),
                    description = evObj.stringOrNull("description").orEmpty(),
                    startMillis = startMillis,
                    endMillis = endMillis,
                    isAllDay = evObj.boolOrNull("isAllDay") ?: false,
                    recurrenceRule = evObj.stringOrNull("recurrenceRule").orEmpty().trim(),
                    exDates = evObj.stringOrNull("exDates").orEmpty().trim(),
                    reminderMinutes = evObj.intOrNull("reminderMinutes")?.takeIf { it >= 0 },
                    updatedAt = evObj.longOrNull("updatedAt")?.takeIf { it > 0L } ?: 0L
                )
            }
            BackupCalendar(
                name = name,
                colorHex = colorHex,
                isVisible = isVisible,
                events = events
            )
        }

        BackupPayload(
            version = version,
            exportedAt = exportedAt,
            preferences = preferences,
            calendars = calendars
        )
    }

    private fun jsonString(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        out.append(String.format("\\u%04x", ch.code))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        out.append('"')
        return out.toString()
    }

    private class JsonObj(val map: Map<String, Any?>) {
        fun stringOrNull(key: String): String? = map[key] as? String
        fun boolOrNull(key: String): Boolean? = map[key] as? Boolean
        fun longOrNull(key: String): Long? = (map[key] as? Number)?.toLong()
        fun intOrNull(key: String): Int? = (map[key] as? Number)?.toInt()
        fun objOrNull(key: String): JsonObj? = map[key] as? JsonObj
        @Suppress("UNCHECKED_CAST")
        fun arrayOrNull(key: String): List<Any?>? = map[key] as? List<Any?>
    }

    private class JsonParser(private val input: String) {
        private var pos = 0
        private var depth = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWhitespace() {
            while (pos < input.length && input[pos] in charArrayOf(' ', '\t', '\r', '\n')) {
                pos++
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at $pos")
            }
        }

        private fun parseObject(): JsonObj {
            if (++depth > 16) throw IllegalArgumentException("JSON nesting too deep")
            pos++ // skip '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < input.length && input[pos] == '}') {
                pos++
                depth--
                return JsonObj(map)
            }
            while (true) {
                skipWhitespace()
                if (pos >= input.length || input[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= input.length || input[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at $pos")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated JSON object")
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        depth--
                        return JsonObj(map)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            if (++depth > 16) throw IllegalArgumentException("JSON nesting too deep")
            pos++ // skip '['
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < input.length && input[pos] == ']') {
                pos++
                depth--
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated JSON array")
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        depth--
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // skip '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape sequence")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid hex '$hex'")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            val raw = input.substring(start, pos)
            return if (isFloat) {
                raw.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number '$raw'")
            } else {
                raw.toLongOrNull() ?: throw IllegalArgumentException("Invalid integer '$raw'")
            }
        }

        private fun <T> parseLiteral(expected: String, result: T): T {
            if (!input.startsWith(expected, pos)) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos += expected.length
            return result
        }
    }
}
