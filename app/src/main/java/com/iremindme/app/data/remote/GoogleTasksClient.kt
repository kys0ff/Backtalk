package com.iremindme.app.data.remote

import java.io.IOException
import java.net.URLEncoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Result wrapper for Google REST API calls used by optional Tasks and Calendar sync.
 * Never embeds credentials or logs sensitive request/response bodies.
 */
sealed class GoogleApiResult<out T> {
    data class Success<T>(val data: T) : GoogleApiResult<T>()
    data class NotFound(val message: String = "Remote resource not found") : GoogleApiResult<Nothing>()
    data class AuthExpired(val code: Int = 401, val message: String = "Google authorization expired") : GoogleApiResult<Nothing>()
    data class NetworkError(val message: String = "Network unavailable") : GoogleApiResult<Nothing>()
    data class ApiError(val code: Int, val message: String) : GoogleApiResult<Nothing>()
}

@Serializable
data class GoogleTaskDto(
    val id: String? = null,
    val title: String? = null,
    val notes: String? = null,
    val due: String? = null,
    val status: String? = null,
    val updated: String? = null,
    val etag: String? = null
)

/**
 * Minimal Google Tasks REST v1 client reusing [DriveAccessTokenProvider] and [DriveHttpTransport].
 * Requests least-privilege access via [SCOPE_TASKS]; contains no embedded OAuth secrets.
 */
class GoogleTasksClient(
    private val tokenProvider: DriveAccessTokenProvider,
    private val transport: DriveHttpTransport = HttpUrlConnectionDriveTransport(),
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    suspend fun upsertTask(
        task: GoogleTaskDto,
        taskListId: String = DEFAULT_TASK_LIST_ID,
        existingTaskId: String? = task.id
    ): GoogleApiResult<GoogleTaskDto> {
        val token = getTokenOrAuthError() ?: return GoogleApiResult.AuthExpired(
            code = 401,
            message = "Google Tasks authorization required or expired"
        )
        val encodedListId = encodePathSegment(taskListId)
        val isUpdate = !existingTaskId.isNullOrBlank()
        val url = if (isUpdate) {
            "$baseUrl/lists/$encodedListId/tasks/${encodePathSegment(existingTaskId!!)}"
        } else {
            "$baseUrl/lists/$encodedListId/tasks"
        }
        val method = if (isUpdate) "PATCH" else "POST"
        val body = json.encodeToString(task).toByteArray(Charsets.UTF_8)
        return executeAndMap(
            method = method,
            url = url,
            token = token,
            contentType = "application/json; charset=UTF-8",
            body = body
        ) { resp -> json.decodeFromString<GoogleTaskDto>(resp.decodeToString()) }
    }

    suspend fun completeTask(
        taskId: String,
        taskListId: String = DEFAULT_TASK_LIST_ID
    ): GoogleApiResult<GoogleTaskDto> {
        val token = getTokenOrAuthError() ?: return GoogleApiResult.AuthExpired(
            code = 401,
            message = "Google Tasks authorization required or expired"
        )
        val url = "$baseUrl/lists/${encodePathSegment(taskListId)}/tasks/${encodePathSegment(taskId)}"
        val body = json.encodeToString(GoogleTaskDto(id = taskId, status = STATUS_COMPLETED))
            .toByteArray(Charsets.UTF_8)
        return executeAndMap(
            method = "PATCH",
            url = url,
            token = token,
            contentType = "application/json; charset=UTF-8",
            body = body
        ) { resp -> json.decodeFromString<GoogleTaskDto>(resp.decodeToString()) }
    }

    suspend fun deleteTask(
        taskId: String,
        taskListId: String = DEFAULT_TASK_LIST_ID
    ): GoogleApiResult<Unit> {
        val token = getTokenOrAuthError() ?: return GoogleApiResult.AuthExpired(
            code = 401,
            message = "Google Tasks authorization required or expired"
        )
        val url = "$baseUrl/lists/${encodePathSegment(taskListId)}/tasks/${encodePathSegment(taskId)}"
        return executeAndMap(
            method = "DELETE",
            url = url,
            token = token
        ) { Unit }
    }

    suspend fun getTask(
        taskId: String,
        taskListId: String = DEFAULT_TASK_LIST_ID
    ): GoogleApiResult<GoogleTaskDto> {
        val token = getTokenOrAuthError() ?: return GoogleApiResult.AuthExpired(
            code = 401,
            message = "Google Tasks authorization required or expired"
        )
        val url = "$baseUrl/lists/${encodePathSegment(taskListId)}/tasks/${encodePathSegment(taskId)}"
        return executeAndMap(
            method = "GET",
            url = url,
            token = token
        ) { resp -> json.decodeFromString<GoogleTaskDto>(resp.decodeToString()) }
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
            return GoogleApiResult.NetworkError(e.message ?: "Network error contacting Google Tasks")
        } catch (e: Exception) {
            return GoogleApiResult.NetworkError(e.message ?: "Unexpected transport error")
        }

        return when {
            code in 200..299 -> runCatching { decode(resp) }
                .fold(
                    onSuccess = { GoogleApiResult.Success(it) },
                    onFailure = { GoogleApiResult.ApiError(code, "Failed to parse Google Tasks response") }
                )
            code == 404 -> GoogleApiResult.NotFound("Google Task not found (404)")
            code == 401 || code == 403 -> GoogleApiResult.AuthExpired(
                code = code,
                message = "Google Tasks authorization expired ($code)"
            )
            else -> GoogleApiResult.ApiError(code, "Google Tasks API error ($code)")
        }
    }

    private fun encodePathSegment(segment: String): String {
        if (segment == DEFAULT_TASK_LIST_ID) return segment
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    companion object {
        const val SCOPE_TASKS = "https://www.googleapis.com/auth/tasks"
        const val DEFAULT_BASE_URL = "https://tasks.googleapis.com/tasks/v1"
        const val DEFAULT_TASK_LIST_ID = "@default"
        const val STATUS_NEEDS_ACTION = "needsAction"
        const val STATUS_COMPLETED = "completed"
    }
}
