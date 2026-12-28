package com.hafif.launcher.extended.update

import com.hafif.launcher.extended.core.HttpFetcher
import com.hafif.launcher.extended.core.MAX_HTTP_BODY_BYTES
import com.hafif.launcher.extended.core.MiniJson
import com.hafif.launcher.extended.core.ResponseTooLargeException
import com.hafif.launcher.extended.core.optBoolean
import com.hafif.launcher.extended.core.optString
import java.net.URI

internal sealed interface ReleaseCheckResult {
    data class UpdateAvailable(
        val version: String,
        val htmlUrl: String,
        val notes: String,
        val etag: String?,
    ) : ReleaseCheckResult

    data class UpToDate(val etag: String?) : ReleaseCheckResult
    data object NotModified : ReleaseCheckResult
    data object NoReleaseFound : ReleaseCheckResult
    data object RateLimited : ReleaseCheckResult
    data class Failed(val reason: String) : ReleaseCheckResult
}

internal class GitHubReleaseClient(
    private val fetcher: HttpFetcher,
) {
    fun checkLatest(currentVersion: String, cachedEtag: String?): ReleaseCheckResult {
        val headers = LinkedHashMap<String, String>()
        headers["Accept"] = "application/vnd.github+json"
        headers["X-GitHub-Api-Version"] = "2022-11-28"
        if (!cachedEtag.isNullOrBlank()) {
            headers["If-None-Match"] = cachedEtag
        }
        val response = try {
            fetcher.get(LATEST_RELEASE_URL, headers, MAX_HTTP_BODY_BYTES)
        } catch (_: ResponseTooLargeException) {
            return ReleaseCheckResult.Failed("Response exceeded 256 KiB")
        } catch (e: Exception) {
            return ReleaseCheckResult.Failed(e.message ?: "Network error")
        }

        return when (response.code) {
            304 -> ReleaseCheckResult.NotModified
            403, 429 -> ReleaseCheckResult.RateLimited
            404 -> ReleaseCheckResult.NoReleaseFound
            in 200..299 -> parseReleaseResponse(currentVersion, response.body, response.etag)
            else -> ReleaseCheckResult.Failed("HTTP ${response.code}")
        }
    }

    private fun parseReleaseResponse(
        currentVersion: String,
        body: String,
        etag: String?,
    ): ReleaseCheckResult {
        val obj = try {
            MiniJson.parseObject(body)
        } catch (_: Exception) {
            return ReleaseCheckResult.Failed("Malformed JSON")
        }
        val isDraft = obj.optBoolean("draft") ?: false
        val isPrerelease = obj.optBoolean("prerelease") ?: false
        if (isDraft || isPrerelease) {
            return ReleaseCheckResult.UpToDate(etag)
        }
        val tagName = obj.optString("tag_name")?.trim().orEmpty()
        val htmlUrl = obj.optString("html_url")?.trim().orEmpty()
        if (tagName.isEmpty() || Semver.parse(tagName) == null) {
            return ReleaseCheckResult.Failed("Invalid release tag")
        }
        if (!isTrustedReleaseUrl(htmlUrl)) {
            return ReleaseCheckResult.Failed("Untrusted release URL")
        }
        return if (Semver.isNewer(tagName, currentVersion)) {
            ReleaseCheckResult.UpdateAvailable(
                version = tagName,
                htmlUrl = htmlUrl,
                notes = obj.optString("body")?.take(800).orEmpty(),
                etag = etag,
            )
        } else {
            ReleaseCheckResult.UpToDate(etag)
        }
    }

    companion object {
        const val REPO_PATH = "/hypf1xy/Mutlu/releases/"
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/hypf1xy/Mutlu/releases/latest"

        fun isTrustedReleaseUrl(rawUrl: String): Boolean = runCatching {
            val uri = URI(rawUrl)
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.host.equals("github.com", ignoreCase = true) &&
                uri.rawPath.startsWith(REPO_PATH)
        }.getOrDefault(false)
    }
}
