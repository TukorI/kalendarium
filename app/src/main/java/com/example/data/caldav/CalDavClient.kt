package com.example.data.caldav

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class CalDavDiscoveryResult(
    val normalizedServerUrl: String,
    val principalUrl: String,
    val calendarHomeUrl: String,
    val calendars: List<CalDavCalendarInfo>
)

class CalDavException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Direct FOSS CalDAV client using OkHttp (RFC 4791 / WebDAV).
 * Never logs credentials or Authorization headers.
 */
class CalDavClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val icsMediaType = "text/calendar; charset=utf-8".toMediaType()

    fun validateAndNormalizeUrl(rawUrl: String, allowInsecureHttp: Boolean): HttpUrl {
        val trimmed = rawUrl.trim()
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull()
            ?: throw CalDavException("Ungültige Server-URL.")
        if (!parsed.isHttps && !allowInsecureHttp) {
            throw CalDavException("Aus Sicherheitsgründen ist HTTPS erforderlich (HTTP nur für lokale Server aktivieren).")
        }
        return parsed
    }

    suspend fun discoverCalendars(
        serverUrl: String,
        username: String,
        password: String,
        allowInsecureHttp: Boolean
    ): CalDavDiscoveryResult = withContext(Dispatchers.IO) {
        val baseUrl = validateAndNormalizeUrl(serverUrl, allowInsecureHttp)
        val authHeader = Credentials.basic(username, password, Charsets.UTF_8)

        // 1. Try direct PROPFIND on provided URL or fallback to /.well-known/caldav
        val principalBody = """
            <?xml version="1.0" encoding="utf-8" ?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:current-user-principal />
              </d:prop>
            </d:propfind>
        """.trimIndent()

        var entryUrl = baseUrl
        var principalHref = runCatching {
            val xml = executeWebDav(entryUrl, "PROPFIND", "0", principalBody, authHeader)
            CalDavXmlParser.parseFirstHrefForTag(xml, "current-user-principal")
        }.getOrNull()

        if (principalHref == null) {
            val wellKnownUrl = baseUrl.newBuilder().encodedPath("/.well-known/caldav").build()
            principalHref = runCatching {
                val xml = executeWebDav(wellKnownUrl, "PROPFIND", "0", principalBody, authHeader)
                entryUrl = wellKnownUrl
                CalDavXmlParser.parseFirstHrefForTag(xml, "current-user-principal")
            }.getOrNull()
        }

        if (principalHref == null && !baseUrl.encodedPath.contains("remote.php/dav")) {
            val nextcloudUrl = baseUrl.newBuilder().addPathSegments("remote.php/dav").build()
            val xml = executeWebDav(nextcloudUrl, "PROPFIND", "0", principalBody, authHeader)
            entryUrl = nextcloudUrl
            principalHref = CalDavXmlParser.parseFirstHrefForTag(xml, "current-user-principal")
        }

        val principalUrl = if (principalHref != null) {
            resolveUrl(entryUrl, principalHref)
        } else {
            baseUrl
        }

        // 2. Discover calendar-home-set
        val homeSetBody = """
            <?xml version="1.0" encoding="utf-8" ?>
            <d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:prop>
                <c:calendar-home-set />
              </d:prop>
            </d:propfind>
        """.trimIndent()

        val homeXml = executeWebDav(principalUrl, "PROPFIND", "0", homeSetBody, authHeader)
        val homeHref = CalDavXmlParser.parseFirstHrefForTag(homeXml, "calendar-home-set")
        val calendarHomeUrl = if (homeHref != null) resolveUrl(principalUrl, homeHref) else principalUrl

        // 3. List calendar collections
        val listCalendarsBody = """
            <?xml version="1.0" encoding="utf-8" ?>
            <d:propfind xmlns:d="DAV:" xmlns:cs="http://calendarserver.org/ns/" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:a="http://apple.com/ns/ical/">
              <d:prop>
                <d:resourcetype />
                <d:displayname />
                <a:calendar-color />
                <cs:getctag />
                <c:supported-calendar-component-set />
              </d:prop>
            </d:propfind>
        """.trimIndent()

        val listXml = executeWebDav(calendarHomeUrl, "PROPFIND", "1", listCalendarsBody, authHeader)
        val calendars = CalDavXmlParser.parseCalendarList(listXml)
            .filter { it.supportsVEvent }
            .map { info ->
                info.copy(href = resolveUrl(calendarHomeUrl, info.href).toString())
            }

        CalDavDiscoveryResult(
            normalizedServerUrl = baseUrl.toString(),
            principalUrl = principalUrl.toString(),
            calendarHomeUrl = calendarHomeUrl.toString(),
            calendars = calendars
        )
    }

    suspend fun fetchCalendarEvents(
        calendarUrl: String,
        username: String,
        password: String,
        allowInsecureHttp: Boolean
    ): List<CalDavRemoteEvent> = withContext(Dispatchers.IO) {
        val targetUrl = validateAndNormalizeUrl(calendarUrl, allowInsecureHttp)
        val authHeader = Credentials.basic(username, password, Charsets.UTF_8)

        val reportBody = """
            <?xml version="1.0" encoding="utf-8" ?>
            <c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:prop>
                <d:getetag />
                <c:calendar-data />
              </d:prop>
              <c:filter>
                <c:comp-filter name="VCALENDAR">
                  <c:comp-filter name="VEVENT" />
                </c:comp-filter>
              </c:filter>
            </c:calendar-query>
        """.trimIndent()

        val xml = executeWebDav(targetUrl, "REPORT", "1", reportBody, authHeader)
        CalDavXmlParser.parseCalendarEvents(xml).map { remote ->
            remote.copy(href = resolveUrl(targetUrl, remote.href).toString())
        }
    }

    /**
     * Uploads or updates a single VEVENT (.ics) resource via HTTP PUT.
     * Returns the updated (href, etag) pair.
     */
    suspend fun putEvent(
        targetEventUrl: String,
        icsPayload: String,
        etag: String?,
        username: String,
        password: String,
        allowInsecureHttp: Boolean
    ): Pair<String, String?> = withContext(Dispatchers.IO) {
        val url = validateAndNormalizeUrl(targetEventUrl, allowInsecureHttp)
        val authHeader = Credentials.basic(username, password, Charsets.UTF_8)
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", authHeader)
            .put(icsPayload.toRequestBody(icsMediaType))

        if (!etag.isNullOrBlank()) {
            reqBuilder.header("If-Match", etag)
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, response.message)
                }
                val newEtag = response.header("ETag")
                url.toString() to newEtag
            }
        } catch (e: IOException) {
            throw CalDavException("Netzwerkfehler beim Senden an CalDAV-Server.", e)
        }
    }

    suspend fun deleteEvent(
        targetEventUrl: String,
        etag: String?,
        username: String,
        password: String,
        allowInsecureHttp: Boolean
    ) = withContext(Dispatchers.IO) {
        val url = validateAndNormalizeUrl(targetEventUrl, allowInsecureHttp)
        val authHeader = Credentials.basic(username, password, Charsets.UTF_8)
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", authHeader)
            .delete()

        if (!etag.isNullOrBlank()) {
            reqBuilder.header("If-Match", etag)
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 404) {
                    throw mapHttpError(response.code, response.message)
                }
            }
        } catch (e: IOException) {
            throw CalDavException("Netzwerkfehler beim Löschen auf CalDAV-Server.", e)
        }
    }

    private fun executeWebDav(
        url: HttpUrl,
        method: String,
        depth: String,
        bodyXml: String,
        authHeader: String
    ): String {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", authHeader)
            .header("Depth", depth)
            .header("Content-Type", "application/xml; charset=utf-8")
            .method(method, bodyXml.toRequestBody(xmlMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 207) {
                    throw mapHttpError(response.code, response.message)
                }
                return response.body?.string() ?: ""
            }
        } catch (e: CalDavException) {
            throw e
        } catch (e: IOException) {
            throw CalDavException("Verbindung zum CalDAV-Server fehlgeschlagen: ${e.localizedMessage ?: "Netzwerkfehler"}", e)
        }
    }

    private fun resolveUrl(base: HttpUrl, href: String): HttpUrl {
        return base.resolve(href)
            ?: throw CalDavException("Ungültiger Pfad vom CalDAV-Server erhalten.")
    }

    private fun mapHttpError(code: Int, statusMessage: String): CalDavException {
        return when (code) {
            401 -> CalDavException("Anmeldung fehlgeschlagen (401): Benutzername oder Passwort prüfen.")
            403 -> CalDavException("Zugriff verweigert (403).")
            404 -> CalDavException("CalDAV-Endpunkt nicht gefunden (404). URL prüfen.")
            412 -> CalDavException("Konflikt bei Synchronisation (412): Termin wurde auf dem Server geändert.")
            else -> CalDavException("CalDAV-Fehler ($code): $statusMessage")
        }
    }
}
