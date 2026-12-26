package com.iremindme.app.data.remote

import java.io.IOException
import java.net.URLEncoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class GoogleEventDateTime(
    val dateTime: String? = null,
    val date: String? = null,
    val timeZone: String? = null
)

@Serializable
data class GoogleCalendarEventDto(
    val id: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val start: GoogleEventDateTime? = null,
    val end: GoogleEventDateTime? = null,
    val status: String? = null,
    val updated: String? = null,
    val etag: String? = null
)

/**
 * Minimal Google Calendar REST v3 client reusing [DriveAccessTokenProvider] and [DriveHttpTransport].
 * Requests least-privilege access via [SCOPE_CALENDAR_EVENTS]; contains no embedded OAuth secrets.
 */
class GoogleCalendarClient(
    private val tokenProvider: DriveAccessTokenProvider,
    private val transport: DriveHttpTransport = HttpUrlConnectionDriveTransport(),
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    suspend fun upsertEvent(
        event: GoogleCalendarEventDto,
        calendarId: String = DEFAULT_CALENDAR_ID,
        existingEventId: String? = event.id
    ): GoogleApiResult<GoogleCalendarEventDto> {
        val token = getTokenOrAuthError() ?: return GoogleApiResult.AuthExpired(
            code = 401,
            message = "Google Calendar authorization required or expired"
        )
        val encodedCalendarId = encodePathSegment(calendarId)
        val isUpdate = !existingEventId.isNullOrBlank()
        val url = if (isUpdate) {
            "$baseUrl/calendars/$encodedCalendarId/events/${encodePathSegment(existingEventId!!)}"
        } else {
            "$baseUrl/calendars/$encodedCalendarId/events"
        }
        val method = if (isUpdate) "PATCH" else "POST"
        val body = json.encodeToString(event).toByteArray(Charsets.UTF_8)
        return executeAndMap(
            method = method,
            url = url,
            token = token,
            contentType = "application/json; charset=UTF-8",
            body = body
        ) { resp -> json.decodeFromString<GoogleCalendarEventDto>(resp.decodeToString()) }
    }

    suspend fun deleteEvent(
        eventId: String,
        calendarId: String = DEFAULT_CALENDAR_ID
    ): GoogleApiResult<Unit> {
        val token = getTokenOrAuthError() ?: return GoogleApiResult.AuthExpired(
            code = 401,
            message = "Google Calendar authorization required or expired"
        )
        val url = "$baseUrl/calendars/${encodePathSegment(calendarId)}/events/${encodePathSegment(eventId)}"
        return executeAndMap(
            method = "DELETE",
            url = url,
            token = token
        ) { Unit }
    }

    suspend fun getEvent(
        eventId: String,
        calendarId: String = DEFAULT_CALENDAR_ID
    ): GoogleApiResult<GoogleCalendarEventDto> {
        val token = getTokenOrAuthError() ?: return GoogleApiResult.AuthExpired(
            code = 401,
            message = "Google Calendar authorization required or expired"
        )
        val url = "$baseUrl/calendars/${encodePathSegment(calendarId)}/events/${encodePathSegment(eventId)}"
        return executeAndMap(
            method = "GET",
            url = url,
            token = token
        ) { resp -> json.decodeFromString<GoogleCalendarEventDto>(resp.decodeToString()) }
    }

    private suspend fun getTokenOrAuthError(): String? {
        val token = runCatching { tokenProvider.getAccessToken() }.getOrNull()
        return token?.takeIf { it.isNotBlank() }
    }

    private suspend fun <T> executeAndMap(
        method: String,
        url: String,
        token: String,
        contentType: String? = null,
        body: ByteArray? = null,
        decode: (ByteArray) -> T
    ): GoogleApiResult<T> {
        val (code, resp) = try {
            transport.execute(
                method = method,
                url = url,
                bearerToken = token,
                contentType = contentType,
                body = body
            )
        } catch (e: IOException) {
            return GoogleApiResult.NetworkError(e.message ?: "Network error contacting Google Calendar")
        } catch (e: Exception) {
            return GoogleApiResult.NetworkError(e.message ?: "Unexpected transport error")
        }

        return when {
            code in 200..299 -> runCatching { decode(resp) }
                .fold(
                    onSuccess = { GoogleApiResult.Success(it) },
                    onFailure = { GoogleApiResult.ApiError(code, "Failed to parse Google Calendar response") }
                )
            code == 404 -> GoogleApiResult.NotFound("Google Calendar event not found (404)")
            code == 401 || code == 403 -> GoogleApiResult.AuthExpired(
                code = code,
                message = "Google Calendar authorization expired ($code)"
            )
            else -> GoogleApiResult.ApiError(code, "Google Calendar API error ($code)")
        }
    }

    private fun encodePathSegment(segment: String): String {
        if (segment == DEFAULT_CALENDAR_ID) return segment
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    companion object {
        const val SCOPE_CALENDAR_EVENTS = "https://www.googleapis.com/auth/calendar.events"
        const val DEFAULT_BASE_URL = "https://www.googleapis.com/calendar/v3"
        const val DEFAULT_CALENDAR_ID = "primary"
    }
}
