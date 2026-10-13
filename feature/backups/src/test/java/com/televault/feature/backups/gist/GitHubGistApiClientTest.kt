package com.televault.feature.backups.gist

import com.televault.core.common.model.AppResult
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GitHubGistApiClientTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var client: GitHubGistApiClient

    @Before
    fun setup() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
        client = GitHubGistApiClient(OkHttpClient())
        client.setCustomBaseUrl(mockWebServer.url("/").toString())
    }

    @After
    fun teardown() {
        mockWebServer.shutdown()
    }

    @Test
    fun testValidatePatSuccess() {
        val jsonResponse = """{"login":"octocat","id":1}"""
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(jsonResponse)
                .addHeader("x-oauth-scopes", "gist")
                .addHeader("x-ratelimit-remaining", "4999")
        )

        val result = client.validatePat("ghp_testtoken123")
        assertTrue(result is AppResult.Success)
        val user = (result as AppResult.Success).data
        assertEquals("octocat", user.login)
        assertEquals(1L, user.id)
    }

    @Test
    fun testValidatePatUnauthorized() {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"message":"Bad credentials"}""")
        )

        val result = client.validatePat("ghp_revoked")
        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).message
        assertTrue(err.contains("401"))
    }

    @Test
    fun testValidatePatRateLimitExceeded() {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("x-ratelimit-remaining", "0")
                .setBody("""{"message":"API rate limit exceeded"}""")
        )

        val result = client.validatePat("ghp_ratelimited")
        assertTrue(result is AppResult.Error)
        val err = (result as AppResult.Error).message
        assertTrue(err.contains("rate limit", ignoreCase = true))
    }

    @Test
    fun testCreateAndGetGist() {
        val gistId = "gist123abc"
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"id":"$gistId","html_url":"https://gist.github.com/$gistId","updated_at":"2026-10-13T12:00:00Z"}""")
        )

        val createRes = client.createBackupGist("ghp_test", """{"version":1}""")
        assertTrue(createRes is AppResult.Success)
        assertEquals(gistId, (createRes as AppResult.Success).data.id)

        // Now test get
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{
                    "id":"$gistId",
                    "files":{
                        "televault_encrypted_backup.json":{
                            "content":"{\"version\":1,\"ciphertext\":\"abc\"}"
                        }
                    }
                }""")
        )

        val getRes = client.getGistPayload("ghp_test", gistId)
        assertTrue(getRes is AppResult.Success)
        assertEquals("{\"version\":1,\"ciphertext\":\"abc\"}", (getRes as AppResult.Success).data)
    }

    @Test
    fun testDeleteGist() {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(204)
        )

        val delRes = client.deleteBackupGist("ghp_test", "gist123abc")
        assertTrue(delRes is AppResult.Success)
    }
}
