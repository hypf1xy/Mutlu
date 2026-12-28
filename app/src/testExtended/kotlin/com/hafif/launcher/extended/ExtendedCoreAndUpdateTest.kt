package com.hafif.launcher.extended

import com.hafif.launcher.extended.core.ExtendedKeyValueStore
import com.hafif.launcher.extended.core.HttpFetcher
import com.hafif.launcher.extended.core.HttpResponse
import com.hafif.launcher.extended.core.MAX_HTTP_BODY_BYTES
import com.hafif.launcher.extended.core.ResponseTooLargeException
import com.hafif.launcher.extended.core.TokenCipher
import com.hafif.launcher.extended.core.TokenVault
import com.hafif.launcher.extended.core.readStreamCapped
import com.hafif.launcher.extended.update.GitHubReleaseClient
import com.hafif.launcher.extended.update.ReleaseCheckResult
import com.hafif.launcher.extended.update.Semver
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class InMemoryKeyValueStore : ExtendedKeyValueStore {
    private val map = HashMap<String, Any?>()
    override fun getString(key: String, default: String?): String? = (map[key] as? String) ?: default
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }

    override fun getBoolean(key: String, default: Boolean): Boolean = (map[key] as? Boolean) ?: default
    override fun putBoolean(key: String, value: Boolean) {
        map[key] = value
    }

    override fun getInt(key: String, default: Int): Int = (map[key] as? Int) ?: default
    override fun putInt(key: String, value: Int) {
        map[key] = value
    }

    override fun getLong(key: String, default: Long): Long = (map[key] as? Long) ?: default
    override fun putLong(key: String, value: Long) {
        map[key] = value
    }
}

internal object FakeTokenCipher : TokenCipher {
    override fun encrypt(plain: String): String = "enc:${plain.reversed()}"
    override fun decrypt(encoded: String): String? =
        if (encoded.startsWith("enc:")) encoded.removePrefix("enc:").reversed() else null
}

class ExtendedCoreAndUpdateTest {

    @Test(expected = ResponseTooLargeException::class)
    fun readStreamCappedRejectsOversizedBody() {
        val oversized = ByteArray(MAX_HTTP_BODY_BYTES + 1) { 'a'.code.toByte() }
        readStreamCapped(ByteArrayInputStream(oversized), MAX_HTTP_BODY_BYTES)
    }

    @Test
    fun readStreamCappedAcceptsExactLimit() {
        val exact = ByteArray(128) { 'x'.code.toByte() }
        assertEquals(128, readStreamCapped(ByteArrayInputStream(exact), 128).length)
    }

    @Test
    fun tokenVaultRoundTripRotateAndRevoke() {
        val store = InMemoryKeyValueStore()
        val vault = TokenVault(store, FakeTokenCipher)
        assertNull(vault.peekToken())

        val first = vault.getOrCreateToken()
        assertTrue(first.length >= 32)
        assertTrue(vault.verifyBearerToken(first))
        assertFalse(vault.verifyBearerToken("wrong-token"))

        // Reload from store
        val reloaded = TokenVault(store, FakeTokenCipher)
        assertEquals(first, reloaded.peekToken())

        val rotated = vault.rotateToken()
        assertNotEquals(first, rotated)
        assertFalse(vault.verifyBearerToken(first))
        assertTrue(vault.verifyBearerToken(rotated))

        vault.revokeToken()
        assertNull(vault.peekToken())
        assertFalse(vault.verifyBearerToken(rotated))
    }

    @Test
    fun semverOrderingHandlesPrefixAndPrerelease() {
        assertTrue(Semver.isNewer("v0.9.0", "0.8.1"))
        assertTrue(Semver.isNewer("1.0.0", "1.0.0-rc.1"))
        assertTrue(Semver.isNewer("1.0.0-beta.2", "1.0.0-beta.1"))
        assertFalse(Semver.isNewer("v0.8.1", "0.8.1"))
        assertFalse(Semver.isNewer("0.8.0", "0.8.1"))
        assertFalse(Semver.isNewer("0.8.1+build.42", "0.8.1"))
        assertNull(Semver.parse("not-a-version"))
    }

    @Test
    fun gitHubReleaseClientHandlesValidNewer304RateLimitAndUntrustedUrl() {
        var sentEtag: String? = null
        val okClient = GitHubReleaseClient(object : HttpFetcher {
            override fun get(url: String, headers: Map<String, String>, maxBytes: Int): HttpResponse {
                sentEtag = headers["If-None-Match"]
                return HttpResponse(
                    code = 200,
                    body = """{"tag_name":"v0.9.0","html_url":"https://github.com/hypf1xy/Mutlu/releases/tag/v0.9.0","draft":false,"prerelease":false,"body":"Notes"}""",
                    etag = "\"abc123\"",
                )
            }
        })
        val upd = okClient.checkLatest("0.8.1", "\"old\"")
        assertEquals("\"old\"", sentEtag)
        assertTrue(upd is ReleaseCheckResult.UpdateAvailable)
        assertEquals("v0.9.0", (upd as ReleaseCheckResult.UpdateAvailable).version)

        val notMod = GitHubReleaseClient(object : HttpFetcher {
            override fun get(url: String, headers: Map<String, String>, maxBytes: Int) = HttpResponse(304, "")
        }).checkLatest("0.8.1", "\"abc123\"")
        assertEquals(ReleaseCheckResult.NotModified, notMod)

        val rateLimited = GitHubReleaseClient(object : HttpFetcher {
            override fun get(url: String, headers: Map<String, String>, maxBytes: Int) = HttpResponse(429, "")
        }).checkLatest("0.8.1", null)
        assertEquals(ReleaseCheckResult.RateLimited, rateLimited)

        val badUrl = GitHubReleaseClient(object : HttpFetcher {
            override fun get(url: String, headers: Map<String, String>, maxBytes: Int) = HttpResponse(
                200,
                """{"tag_name":"v9.9.9","html_url":"https://evil.example/hypf1xy/Mutlu/releases/tag/v9.9.9","draft":false,"prerelease":false}""",
            )
        }).checkLatest("0.8.1", null)
        assertTrue(badUrl is ReleaseCheckResult.Failed)

        val tooLarge = GitHubReleaseClient(object : HttpFetcher {
            override fun get(url: String, headers: Map<String, String>, maxBytes: Int): HttpResponse {
                throw ResponseTooLargeException(maxBytes)
            }
        }).checkLatest("0.8.1", null)
        assertTrue(tooLarge is ReleaseCheckResult.Failed)

        val malformed = GitHubReleaseClient(object : HttpFetcher {
            override fun get(url: String, headers: Map<String, String>, maxBytes: Int) = HttpResponse(200, "{bad")
        }).checkLatest("0.8.1", null)
        assertTrue(malformed is ReleaseCheckResult.Failed)
    }
}
