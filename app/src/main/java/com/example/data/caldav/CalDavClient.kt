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
import okhttp3.Response
import java.io.ByteArrayOutputStream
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
 * Enforces HTTPS, same-origin href/redirect verification, bounded response sizes,
 * and never logs credentials or Authorization headers.
 */
class CalDavClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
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
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            throw CalDavException("Zugangsdaten bitte nicht in der URL, sondern in den Eingabefeldern angeben.")
        }
        if (!parsed.isHttps) {
            val isLoopback = isLoopbackHost(parsed.host)
            if (!allowInsecureHttp || !isLoopback) {
                throw CalDavException("Aus Sicherheitsgründen ist eine verschlüsselte HTTPS-Verbindung erforderlich.")
            }
        }
        return parsed
    }

    internal fun resolveSameOriginUrl(base: HttpUrl, href: String, allowInsecureHttp: Boolean): HttpUrl {
        val resolved = base.resolve(href.trim())
            ?: throw CalDavException("Ungültiger Pfad vom CalDAV-Server erhalten.")
        if (resolved.username.isNotEmpty() || resolved.password.isNotEmpty()) {
            throw CalDavException("Sicherheitsabbruch: Server-Verweis enthält eingebettete Zugangsdaten.")
        }
        if (!resolved.host.equals(base.host, ignoreCase = true) || resolved.port != base.port) {
            throw CalDavException("Sicherheitsabbruch: Server-Verweis zeigt auf ein fremdes Ziel (${resolved.host}:${resolved.port}).")
        }
        if (base.isHttps && !resolved.isHttps) {
            throw CalDavException("Sicherheitsabbruch: Herabstufung von HTTPS auf unverschlüsseltes HTTP blockiert.")
        }
        if (!resolved.isHttps && (!allowInsecureHttp || !isLoopbackHost(resolved.host))) {
            throw CalDavException("Aus Sicherheitsgründen ist eine verschlüsselte HTTPS-Verbindung erforderlich.")
        }
        return resolved
    }

    suspend fun discoverCalendars(
        serverUrl: String,
        username: String,
        password: String,
        allowInsecureHttp: Boolean
    ): CalDavDiscoveryResult = withContext(Dispatchers.IO) {
        val baseUrl = validateAndNormalizeUrl(serverUrl, allowInsecureHttp)
        val authHeader = Credentials.basic(username, password, Charsets.UTF_8)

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
            val xml = executeWebDav(entryUrl, "PROPFIND", "0", principalBody, authHeader, allowInsecureHttp)
            CalDavXmlParser.parseFirstHrefForTag(xml, "current-user-principal")
        }.getOrNull()

        if (principalHref == null) {
            val wellKnownUrl = baseUrl.newBuilder().encodedPath("/.well-known/caldav").build()
            principalHref = runCatching {
                val xml = executeWebDav(wellKnownUrl, "PROPFIND", "0", principalBody, authHeader, allowInsecureHttp)
                entryUrl = wellKnownUrl
                CalDavXmlParser.parseFirstHrefForTag(xml, "current-user-principal")
            }.getOrNull()
        }

        if (principalHref == null && !baseUrl.encodedPath.contains("remote.php/dav")) {
            val nextcloudUrl = baseUrl.newBuilder().addPathSegments("remote.php/dav").build()
            principalHref = runCatching {
                val xml = executeWebDav(nextcloudUrl, "PROPFIND", "0", principalBody, authHeader, allowInsecureHttp)
                entryUrl = nextcloudUrl
                CalDavXmlParser.parseFirstHrefForTag(xml, "current-user-principal")
            }.getOrNull()
        }

        val principalUrl = if (principalHref != null) {
            resolveSameOriginUrl(entryUrl, principalHref, allowInsecureHttp)
        } else {
            baseUrl
        }

        val homeSetBody = """
            <?xml version="1.0" encoding="utf-8" ?>
            <d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:prop>
                <c:calendar-home-set />
              </d:prop>
            </d:propfind>
        """.trimIndent()

        val homeXml = executeWebDav(principalUrl, "PROPFIND", "0", homeSetBody, authHeader, allowInsecureHttp)
        val homeHref = CalDavXmlParser.parseFirstHrefForTag(homeXml, "calendar-home-set")
        val calendarHomeUrl = if (homeHref != null) {
            resolveSameOriginUrl(principalUrl, homeHref, allowInsecureHttp)
        } else {
            principalUrl
        }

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

        val listXml = executeWebDav(calendarHomeUrl, "PROPFIND", "1", listCalendarsBody, authHeader, allowInsecureHttp)
        val calendars = CalDavXmlParser.parseCalendarList(listXml)
            .filter { it.supportsVEvent }
            .map { info ->
                info.copy(href = resolveSameOriginUrl(calendarHomeUrl, info.href, allowInsecureHttp).toString())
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

        val xml = executeWebDav(targetUrl, "REPORT", "1", reportBody, authHeader, allowInsecureHttp)
        CalDavXmlParser.parseCalendarEvents(xml).map { remote ->
            remote.copy(href = resolveSameOriginUrl(targetUrl, remote.href, allowInsecureHttp).toString())
        }
    }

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

        executeWithSafeRedirects(
            initialUrl = url,
            allowInsecureHttp = allowInsecureHttp,
            buildRequest = { target ->
                Request.Builder()
                    .url(target)
                    .header("Authorization", authHeader)
                    .put(icsPayload.toRequestBody(icsMediaType))
                    .apply {
                        if (!etag.isNullOrBlank()) header("If-Match", etag)
                    }
                    .build()
            },
            onResponse = { finalUrl, response ->
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, response.message)
                }
                finalUrl.toString() to response.header("ETag")
            }
        )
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

        executeWithSafeRedirects(
            initialUrl = url,
            allowInsecureHttp = allowInsecureHttp,
            buildRequest = { target ->
                Request.Builder()
                    .url(target)
                    .header("Authorization", authHeader)
                    .delete()
                    .apply {
                        if (!etag.isNullOrBlank()) header("If-Match", etag)
                    }
                    .build()
            },
            onResponse = { _, response ->
                if (!response.isSuccessful && response.code != 404) {
                    throw mapHttpError(response.code, response.message)
                }
            }
        )
    }

    private fun executeWebDav(
        url: HttpUrl,
        method: String,
        depth: String,
        bodyXml: String,
        authHeader: String,
        allowInsecureHttp: Boolean
    ): String {
        return executeWithSafeRedirects(
            initialUrl = url,
            allowInsecureHttp = allowInsecureHttp,
            buildRequest = { target ->
                Request.Builder()
                    .url(target)
                    .header("Authorization", authHeader)
                    .header("Depth", depth)
                    .header("Content-Type", "application/xml; charset=utf-8")
                    .method(method, bodyXml.toRequestBody(xmlMediaType))
                    .build()
            },
            onResponse = { _, response ->
                if (!response.isSuccessful && response.code != 207) {
                    throw mapHttpError(response.code, response.message)
                }
                readBoundedUtf8(response, MAX_WEBDAV_RESPONSE_BYTES)
            }
        )
    }

    private fun <T> executeWithSafeRedirects(
        initialUrl: HttpUrl,
        allowInsecureHttp: Boolean,
        buildRequest: (HttpUrl) -> Request,
        onResponse: (HttpUrl, Response) -> T
    ): T {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECT_HOPS) {
            val request = buildRequest(currentUrl)
            try {
                client.newCall(request).execute().use { response ->
                    val code = response.code
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        if (hop >= MAX_REDIRECT_HOPS) {
                            throw CalDavException("Zu viele Weiterleitungen vom CalDAV-Server.")
                        }
                        val location = response.header("Location")
                            ?: throw CalDavException("Ungültige Weiterleitung ohne Zieladresse.")
                        currentUrl = resolveSameOriginUrl(currentUrl, location, allowInsecureHttp)
                        return@use
                    }
                    return onResponse(currentUrl, response)
                }
            } catch (e: CalDavException) {
                throw e
            } catch (e: IOException) {
                throw CalDavException(
                    "Verbindung zum CalDAV-Server fehlgeschlagen: ${e.localizedMessage ?: "Netzwerkfehler"}",
                    e
                )
            }
        }
        throw CalDavException("Zu viele Weiterleitungen vom CalDAV-Server.")
    }

    private fun readBoundedUtf8(response: Response, maxBytes: Int): String {
        val body = response.body ?: return ""
        val contentLength = body.contentLength()
        if (contentLength > maxBytes) {
            throw CalDavException("Antwort des CalDAV-Servers ist zu groß.")
        }
        body.byteStream().use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw CalDavException("Antwort des CalDAV-Servers überschreitet das Sicherheitslimit.")
                }
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    private fun isLoopbackHost(host: String): Boolean {
        val lower = host.lowercase()
        return lower == "localhost" || lower == "127.0.0.1" || lower == "::1"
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

    companion object {
        private const val MAX_REDIRECT_HOPS = 5
        private const val MAX_WEBDAV_RESPONSE_BYTES = 10 * 1024 * 1024
    }
}
