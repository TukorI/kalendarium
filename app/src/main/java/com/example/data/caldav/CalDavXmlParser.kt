package com.example.data.caldav

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

data class CalDavCalendarInfo(
    val href: String,
    val displayName: String,
    val colorHex: Long?,
    val cTag: String?,
    val supportsVEvent: Boolean
)

data class CalDavRemoteEvent(
    val href: String,
    val etag: String?,
    val calendarData: String
)

/**
 * Safe XmlPullParser-based WebDAV / CalDAV multistatus response parser.
 */
object CalDavXmlParser {

    fun parseFirstHrefForTag(xml: String, targetLocalName: String): String? {
        val parser = newSafeParser(xml)
        var insideTarget = false
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val local = localName(parser.name)
                    if (local.equals(targetLocalName, ignoreCase = true)) {
                        insideTarget = true
                    } else if (insideTarget && local.equals("href", ignoreCase = true)) {
                        val text = safeNextText(parser).trim()
                        if (text.isNotEmpty()) return text
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (localName(parser.name).equals(targetLocalName, ignoreCase = true)) {
                        insideTarget = false
                    }
                }
            }
            eventType = parser.next()
        }
        return null
    }

    fun parseCalendarList(xml: String): List<CalDavCalendarInfo> {
        val parser = newSafeParser(xml)
        val calendars = mutableListOf<CalDavCalendarInfo>()

        var inResponse = false
        var inResourceType = false
        var inSupportedComp = false
        var href = ""
        var displayName = ""
        var colorStr = ""
        var cTag: String? = null
        var isCalendarCollection = false
        var hasCompRestriction = false
        var supportsVEvent = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val local = localName(parser.name)
                    when {
                        local.equals("response", ignoreCase = true) -> {
                            inResponse = true
                            href = ""
                            displayName = ""
                            colorStr = ""
                            cTag = null
                            isCalendarCollection = false
                            hasCompRestriction = false
                            supportsVEvent = false
                        }
                        inResponse && local.equals("href", ignoreCase = true) && href.isEmpty() -> {
                            href = safeNextText(parser).trim()
                        }
                        inResponse && local.equals("displayname", ignoreCase = true) -> {
                            displayName = safeNextText(parser).trim()
                        }
                        inResponse && local.equals("calendar-color", ignoreCase = true) -> {
                            colorStr = safeNextText(parser).trim()
                        }
                        inResponse && local.equals("getctag", ignoreCase = true) -> {
                            cTag = safeNextText(parser).trim().ifEmpty { null }
                        }
                        inResponse && local.equals("resourcetype", ignoreCase = true) -> {
                            inResourceType = true
                        }
                        inResourceType && local.equals("calendar", ignoreCase = true) -> {
                            isCalendarCollection = true
                        }
                        inResponse && local.equals("supported-calendar-component-set", ignoreCase = true) -> {
                            inSupportedComp = true
                        }
                        inSupportedComp && local.equals("comp", ignoreCase = true) -> {
                            hasCompRestriction = true
                            val nameAttr = parser.getAttributeValue(null, "name")
                            if (nameAttr.equals("VEVENT", ignoreCase = true)) {
                                supportsVEvent = true
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val local = localName(parser.name)
                    when {
                        local.equals("resourcetype", ignoreCase = true) -> inResourceType = false
                        local.equals("supported-calendar-component-set", ignoreCase = true) -> inSupportedComp = false
                        local.equals("response", ignoreCase = true) -> {
                            if (inResponse && isCalendarCollection && href.isNotEmpty()) {
                                val effectiveSupportsVEvent = !hasCompRestriction || supportsVEvent
                                calendars.add(
                                    CalDavCalendarInfo(
                                        href = href,
                                        displayName = displayName.ifBlank {
                                            if (com.example.domain.CalDate.isEnglishLocale()) "Calendar" else "Kalender"
                                        },
                                        colorHex = parseCssHexColor(colorStr),
                                        cTag = cTag,
                                        supportsVEvent = effectiveSupportsVEvent
                                    )
                                )
                            }
                            inResponse = false
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return calendars
    }

    fun parseCalendarEvents(xml: String): List<CalDavRemoteEvent> {
        val parser = newSafeParser(xml)
        val events = mutableListOf<CalDavRemoteEvent>()
        var inResponse = false
        var href = ""
        var etag: String? = null
        var calendarData = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val local = localName(parser.name)
                    when {
                        local.equals("response", ignoreCase = true) -> {
                            inResponse = true
                            href = ""
                            etag = null
                            calendarData = ""
                        }
                        inResponse && local.equals("href", ignoreCase = true) && href.isEmpty() -> {
                            href = safeNextText(parser).trim()
                        }
                        inResponse && local.equals("getetag", ignoreCase = true) -> {
                            etag = safeNextText(parser).trim().ifEmpty { null }
                        }
                        inResponse && local.equals("calendar-data", ignoreCase = true) -> {
                            calendarData = safeNextText(parser)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (localName(parser.name).equals("response", ignoreCase = true)) {
                        if (inResponse && href.isNotEmpty() && calendarData.isNotBlank()) {
                            events.add(
                                CalDavRemoteEvent(
                                    href = href,
                                    etag = etag,
                                    calendarData = calendarData
                                )
                            )
                        }
                        inResponse = false
                    }
                }
            }
            eventType = parser.next()
        }
        return events
    }

    private fun safeNextText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.TEXT -> if (depth == 1) sb.append(parser.text.orEmpty())
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return sb.toString()
    }

    private fun newSafeParser(xml: String): XmlPullParser {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        runCatching {
            parser.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false)
        }
        parser.setInput(StringReader(xml))
        return parser
    }

    private fun localName(raw: String?): String {
        if (raw == null) return ""
        val colon = raw.indexOf(':')
        return if (colon >= 0) raw.substring(colon + 1) else raw
    }

    private fun parseCssHexColor(raw: String): Long? {
        val clean = raw.trim().removePrefix("#")
        return when (clean.length) {
            6 -> ("FF$clean").toLongOrNull(16)
            8 -> {
                val rgb = clean.substring(0, 6)
                ("FF$rgb").toLongOrNull(16)
            }
            else -> null
        }
    }
}
