package com.televault.feature.backups.gist

import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class GitHubUser(
    val login: String,
    val id: Long,
    val scopes: List<String> = emptyList()
)

data class GistSummary(
    val id: String,
    val htmlUrl: String,
    val description: String? = null,
    val updatedAt: String? = null
)

@Singleton
open class GitHubGistApiClient(
    private val okHttpClient: OkHttpClient
) {
    @Inject
    constructor() : this(
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    )

    companion object {
        const val GIST_FILENAME = "televault_encrypted_backup.json"
        const val GIST_DESCRIPTION = "TeleVault Encrypted Backup (Credentials & Settings)"
        private const val API_BASE_URL = "https://api.github.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private var baseUrl: String = API_BASE_URL

    fun setCustomBaseUrl(url: String) {
        baseUrl = url.trimEnd('/')
    }

    private fun newRequestBuilder(pat: String, path: String): Request.Builder {
        val cleanPat = pat.trim()
        val authHeader = if (cleanPat.startsWith("Bearer ", ignoreCase = true) || cleanPat.startsWith("token ", ignoreCase = true)) {
            cleanPat
        } else {
            "Bearer $cleanPat"
        }
        return Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", authHeader)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "TeleVault-Android")
    }

    /**
     * Validates the provided PAT by fetching the user profile and checking remaining rate limits.
     */
    open fun validatePat(pat: String): AppResult<GitHubUser> {
        val request = newRequestBuilder(pat, "/user").get().build()
        return try {
            val response = okHttpClient.newCall(request).execute()
            response.use { resp ->
                val code = resp.code
                val remainingRateLimit = resp.header("x-ratelimit-remaining")?.toIntOrNull()
                val scopesHeader = resp.header("x-oauth-scopes") ?: ""
                val scopes = scopesHeader.split(",").map { it.trim() }.filter { it.isNotEmpty() }

                if (remainingRateLimit == 0 || code == 429) {
                    return AppResult.Error(IOException("Rate limit exceeded"), "GitHub API rate limit exceeded. Please wait before retrying.")
                }

                when (code) {
                    200 -> {
                        val body = resp.body?.string().orEmpty()
                        val jsonObj = Json.parseToJsonElement(body).jsonObject
                        val login = jsonObj["login"]?.jsonPrimitive?.content ?: "unknown"
                        val id = jsonObj["id"]?.jsonPrimitive?.longOrNull ?: 0L
                        StructuredLogger.i("GitHubGistApiClient", "PAT successfully validated for user: $login")
                        AppResult.Success(GitHubUser(login = login, id = id, scopes = scopes))
                    }
                    401 -> AppResult.Error(IOException("Unauthorized"), "GitHub PAT is invalid or has been revoked (HTTP 401).")
                    403 -> AppResult.Error(IOException("Forbidden"), "Access forbidden. Ensure your PAT has the 'gist' scope.")
                    else -> AppResult.Error(IOException("HTTP $code"), "GitHub API returned status $code: ${resp.message}")
                }
            }
        } catch (e: Exception) {
            StructuredLogger.e("GitHubGistApiClient", "Network failure validating PAT: ${e.message}", e)
            AppResult.Error(e, "Failed to connect to GitHub: ${e.localizedMessage}")
        }
    }

    /**
     * Searches the user's gists for an existing TeleVault encrypted backup file.
     */
    open fun findBackupGist(pat: String, filename: String = GIST_FILENAME): AppResult<GistSummary?> {
        val request = newRequestBuilder(pat, "/gists").get().build()
        return try {
            val response = okHttpClient.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return parseErrorResponse(resp)
                }
                val body = resp.body?.string().orEmpty()
                val jsonArray = Json.parseToJsonElement(body).jsonArray
                for (elem in jsonArray) {
                    val gist = elem.jsonObject
                    val filesObj = gist["files"]?.jsonObject
                    if (filesObj?.containsKey(filename) == true) {
                        val id = gist["id"]?.jsonPrimitive?.content ?: continue
                        val htmlUrl = gist["html_url"]?.jsonPrimitive?.content.orEmpty()
                        val desc = gist["description"]?.jsonPrimitive?.content
                        val updatedAt = gist["updated_at"]?.jsonPrimitive?.content
                        return AppResult.Success(GistSummary(id = id, htmlUrl = htmlUrl, description = desc, updatedAt = updatedAt))
                    }
                }
                AppResult.Success(null)
            }
        } catch (e: Exception) {
            AppResult.Error(e, "Failed to query user gists: ${e.localizedMessage}")
        }
    }

    /**
     * Creates a new unlisted (secret) gist containing the encrypted JSON envelope.
     */
    open fun createBackupGist(
        pat: String,
        content: String,
        filename: String = GIST_FILENAME,
        description: String = GIST_DESCRIPTION
    ): AppResult<GistSummary> {
        val requestBodyJson = buildJsonObject {
            put("description", description)
            put("public", false)
            put("files", buildJsonObject {
                put(filename, buildJsonObject {
                    put("content", content)
                })
            })
        }.toString()

        val request = newRequestBuilder(pat, "/gists")
            .post(requestBodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            val response = okHttpClient.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return parseErrorResponse(resp)
                }
                val body = resp.body?.string().orEmpty()
                val jsonObj = Json.parseToJsonElement(body).jsonObject
                val id = jsonObj["id"]?.jsonPrimitive?.content.orEmpty()
                val htmlUrl = jsonObj["html_url"]?.jsonPrimitive?.content.orEmpty()
                val updatedAt = jsonObj["updated_at"]?.jsonPrimitive?.content
                StructuredLogger.i("GitHubGistApiClient", "Created secret backup gist: $id")
                AppResult.Success(GistSummary(id = id, htmlUrl = htmlUrl, description = description, updatedAt = updatedAt))
            }
        } catch (e: Exception) {
            AppResult.Error(e, "Failed to create backup gist: ${e.localizedMessage}")
        }
    }

    /**
     * Fetches the raw content of the backup gist by ID.
     */
    open fun getGistPayload(pat: String, gistId: String, filename: String = GIST_FILENAME): AppResult<String> {
        val request = newRequestBuilder(pat, "/gists/$gistId").get().build()
        return try {
            val response = okHttpClient.newCall(request).execute()
            response.use { resp ->
                if (resp.code == 404) {
                    return AppResult.Error(IOException("Gist Not Found"), "Encrypted backup gist ($gistId) was not found on GitHub (404).")
                }
                if (!resp.isSuccessful) {
                    return parseErrorResponse(resp)
                }
                val body = resp.body?.string().orEmpty()
                val jsonObj = Json.parseToJsonElement(body).jsonObject
                val filesObj = jsonObj["files"]?.jsonObject
                val targetFile = filesObj?.get(filename)?.jsonObject
                    ?: return AppResult.Error(IllegalStateException("File missing"), "Backup file '$filename' not found inside gist.")

                val content = targetFile["content"]?.jsonPrimitive?.content.orEmpty()
                if (content.isNotBlank()) {
                    AppResult.Success(content)
                } else {
                    // If content is truncated by GitHub (>1MB), fetch from raw_url
                    val rawUrl = targetFile["raw_url"]?.jsonPrimitive?.content.orEmpty()
                    if (rawUrl.isNotBlank()) {
                        fetchRawUrl(pat, rawUrl)
                    } else {
                        AppResult.Error(IllegalStateException("Empty content"), "Backup content in gist is empty.")
                    }
                }
            }
        } catch (e: Exception) {
            AppResult.Error(e, "Failed to fetch gist payload: ${e.localizedMessage}")
        }
    }

    private fun fetchRawUrl(pat: String, rawUrl: String): AppResult<String> {
        val request = Request.Builder()
            .url(rawUrl)
            .header("Authorization", "Bearer ${pat.trim()}")
            .header("User-Agent", "TeleVault-Android")
            .get()
            .build()
        val resp = okHttpClient.newCall(request).execute()
        return resp.use { r ->
            if (r.isSuccessful) {
                AppResult.Success(r.body?.string().orEmpty())
            } else {
                AppResult.Error(IOException("HTTP ${r.code}"), "Failed to download raw gist file: ${r.code}")
            }
        }
    }

    /**
     * Updates an existing backup gist with a new encrypted payload.
     */
    open fun updateBackupGist(
        pat: String,
        gistId: String,
        content: String,
        filename: String = GIST_FILENAME
    ): AppResult<GistSummary> {
        val requestBodyJson = buildJsonObject {
            put("description", "$GIST_DESCRIPTION (Updated ${System.currentTimeMillis()})")
            put("files", buildJsonObject {
                put(filename, buildJsonObject {
                    put("content", content)
                })
            })
        }.toString()

        val request = newRequestBuilder(pat, "/gists/$gistId")
            .patch(requestBodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            val response = okHttpClient.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return parseErrorResponse(resp)
                }
                val body = resp.body?.string().orEmpty()
                val jsonObj = Json.parseToJsonElement(body).jsonObject
                val id = jsonObj["id"]?.jsonPrimitive?.content.orEmpty()
                val htmlUrl = jsonObj["html_url"]?.jsonPrimitive?.content.orEmpty()
                val updatedAt = jsonObj["updated_at"]?.jsonPrimitive?.content
                StructuredLogger.i("GitHubGistApiClient", "Updated backup gist: $id")
                AppResult.Success(GistSummary(id = id, htmlUrl = htmlUrl, updatedAt = updatedAt))
            }
        } catch (e: Exception) {
            AppResult.Error(e, "Failed to update backup gist: ${e.localizedMessage}")
        }
    }

    /**
     * Deletes the backup gist from GitHub.
     */
    open fun deleteBackupGist(pat: String, gistId: String): AppResult<Unit> {
        val request = newRequestBuilder(pat, "/gists/$gistId").delete().build()
        return try {
            val response = okHttpClient.newCall(request).execute()
            response.use { resp ->
                if (resp.code == 204 || resp.code == 200) {
                    StructuredLogger.i("GitHubGistApiClient", "Deleted backup gist: $gistId")
                    AppResult.Success(Unit)
                } else if (resp.code == 404) {
                    AppResult.Success(Unit) // Already deleted
                } else {
                    parseErrorResponse(resp)
                }
            }
        } catch (e: Exception) {
            AppResult.Error(e, "Failed to delete backup gist: ${e.localizedMessage}")
        }
    }

    private fun <T> parseErrorResponse(response: okhttp3.Response): AppResult<T> {
        val code = response.code
        val remaining = response.header("x-ratelimit-remaining")?.toIntOrNull()
        if (remaining == 0 || code == 429) {
            return AppResult.Error(IOException("Rate limit"), "GitHub API rate limit exceeded. Please wait before retrying.")
        }
        return when (code) {
            401 -> AppResult.Error(IOException("Unauthorized"), "GitHub PAT is invalid or has been revoked (401).")
            403 -> AppResult.Error(IOException("Forbidden"), "Access forbidden. Ensure PAT has 'gist' permission.")
            404 -> AppResult.Error(IOException("Not Found"), "Requested gist resource not found (404).")
            else -> AppResult.Error(IOException("HTTP $code"), "GitHub request failed with HTTP $code: ${response.message}")
        }
    }
}
