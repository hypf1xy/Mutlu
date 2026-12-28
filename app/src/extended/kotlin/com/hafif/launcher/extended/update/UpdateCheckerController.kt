package com.hafif.launcher.extended.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hafif.launcher.extended.core.AndroidKeystoreTokenCipher
import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.HttpsUrlConnectionFetcher
import com.hafif.launcher.extended.core.SharedPrefsKeyValueStore
import com.hafif.launcher.extended.core.TokenVault
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class UpdateStatusKind {
    Idle,
    Checking,
    UpToDate,
    UpdateAvailable,
    RateLimited,
    NoRelease,
    Error,
}

internal data class UpdateUiState(
    val autoCheckEnabled: Boolean = true,
    val currentVersion: String = "",
    val statusKind: UpdateStatusKind = UpdateStatusKind.Idle,
    val availableVersion: String? = null,
    val releaseUrl: String? = null,
    val releaseNotes: String? = null,
    val dismissedVersion: String? = null,
    val lastCheckedMs: Long = 0L,
    val errorDetail: String? = null,
) {
    val showBanner: Boolean
        get() = statusKind == UpdateStatusKind.UpdateAvailable &&
            !availableVersion.isNullOrBlank() &&
            availableVersion != dismissedVersion &&
            !releaseUrl.isNullOrBlank()
}

internal class UpdateCheckerController(
    private val context: Context,
    private val prefs: ExtendedPreferences,
    private val currentVersion: String,
    private val client: GitHubReleaseClient = GitHubReleaseClient(HttpsUrlConnectionFetcher()),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private fun loadInitialState(): UpdateUiState {
        val savedVersion = prefs.updateLatestVersion
        val savedUrl = prefs.updateReleaseUrl
        val isNewer = !savedVersion.isNullOrBlank() &&
            !savedUrl.isNullOrBlank() &&
            GitHubReleaseClient.isTrustedReleaseUrl(savedUrl) &&
            Semver.isNewer(savedVersion, currentVersion)
        return UpdateUiState(
            autoCheckEnabled = prefs.updateCheckEnabled,
            currentVersion = currentVersion,
            statusKind = if (isNewer) UpdateStatusKind.UpdateAvailable else UpdateStatusKind.Idle,
            availableVersion = if (isNewer) savedVersion else null,
            releaseUrl = if (isNewer) savedUrl else null,
            releaseNotes = if (isNewer) prefs.updateReleaseNotes else null,
            dismissedVersion = prefs.updateDismissedVersion,
            lastCheckedMs = prefs.updateLastCheckMs,
        )
    }

    fun syncSchedule() {
        val wm = WorkManager.getInstance(context)
        if (prefs.updateCheckEnabled) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        } else {
            wm.cancelUniqueWork(WORK_NAME)
        }
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        prefs.updateCheckEnabled = enabled
        _state.value = _state.value.copy(autoCheckEnabled = enabled)
        syncSchedule()
    }

    fun checkNow() {
        if (_state.value.statusKind == UpdateStatusKind.Checking) return
        scope.launch {
            performCheck()
        }
    }

    suspend fun performCheck(): ReleaseCheckResult = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(statusKind = UpdateStatusKind.Checking, errorDetail = null)
        val now = System.currentTimeMillis()
        val result = client.checkLatest(currentVersion, prefs.updateEtag)
        prefs.updateLastCheckMs = now
        when (result) {
            is ReleaseCheckResult.UpdateAvailable -> {
                result.etag?.let { prefs.updateEtag = it }
                prefs.updateLatestVersion = result.version
                prefs.updateReleaseUrl = result.htmlUrl
                prefs.updateReleaseNotes = result.notes
                _state.value = _state.value.copy(
                    statusKind = UpdateStatusKind.UpdateAvailable,
                    availableVersion = result.version,
                    releaseUrl = result.htmlUrl,
                    releaseNotes = result.notes,
                    dismissedVersion = prefs.updateDismissedVersion,
                    lastCheckedMs = now,
                    errorDetail = null,
                )
            }
            is ReleaseCheckResult.UpToDate -> {
                result.etag?.let { prefs.updateEtag = it }
                prefs.updateLatestVersion = null
                prefs.updateReleaseUrl = null
                prefs.updateReleaseNotes = null
                _state.value = _state.value.copy(
                    statusKind = UpdateStatusKind.UpToDate,
                    availableVersion = null,
                    releaseUrl = null,
                    releaseNotes = null,
                    lastCheckedMs = now,
                    errorDetail = null,
                )
            }
            ReleaseCheckResult.NotModified -> {
                val refreshed = loadInitialState()
                _state.value = refreshed.copy(
                    statusKind = if (refreshed.availableVersion != null) {
                        UpdateStatusKind.UpdateAvailable
                    } else {
                        UpdateStatusKind.UpToDate
                    },
                    lastCheckedMs = now,
                    errorDetail = null,
                )
            }
            ReleaseCheckResult.NoReleaseFound -> {
                _state.value = _state.value.copy(
                    statusKind = UpdateStatusKind.NoRelease,
                    lastCheckedMs = now,
                    errorDetail = null,
                )
            }
            ReleaseCheckResult.RateLimited -> {
                _state.value = _state.value.copy(
                    statusKind = UpdateStatusKind.RateLimited,
                    lastCheckedMs = now,
                    errorDetail = null,
                )
            }
            is ReleaseCheckResult.Failed -> {
                _state.value = _state.value.copy(
                    statusKind = UpdateStatusKind.Error,
                    lastCheckedMs = now,
                    errorDetail = result.reason,
                )
            }
        }
        result
    }

    fun dismissCurrentUpdate() {
        val ver = _state.value.availableVersion ?: return
        prefs.updateDismissedVersion = ver
        _state.value = _state.value.copy(dismissedVersion = ver)
    }

    fun openReleaseInBrowser(hostContext: Context): Boolean {
        val url = _state.value.releaseUrl ?: return false
        if (!GitHubReleaseClient.isTrustedReleaseUrl(url)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            hostContext.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun shutdown() {
        // Worker manages scheduled checks independently.
    }

    companion object {
        const val WORK_NAME = "mutlu_extended_daily_update"
    }
}

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val store = SharedPrefsKeyValueStore(applicationContext)
        val prefs = ExtendedPreferences(store, TokenVault(store, AndroidKeystoreTokenCipher))
        if (!prefs.updateCheckEnabled) return Result.success()
        val versionName = runCatching {
            applicationContext.packageManager
                .getPackageInfo(applicationContext.packageName, 0)
                .versionName ?: "0.0.0"
        }.getOrDefault("0.0.0")
        val client = GitHubReleaseClient(HttpsUrlConnectionFetcher())
        return when (val res = client.checkLatest(versionName, prefs.updateEtag)) {
            is ReleaseCheckResult.UpdateAvailable -> {
                val now = System.currentTimeMillis()
                prefs.updateLastCheckMs = now
                res.etag?.let { prefs.updateEtag = it }
                prefs.updateLatestVersion = res.version
                prefs.updateReleaseUrl = res.htmlUrl
                prefs.updateReleaseNotes = res.notes
                Result.success()
            }
            is ReleaseCheckResult.UpToDate,
            ReleaseCheckResult.NotModified,
            ReleaseCheckResult.NoReleaseFound,
            ReleaseCheckResult.RateLimited,
            -> {
                prefs.updateLastCheckMs = System.currentTimeMillis()
                Result.success()
            }
            is ReleaseCheckResult.Failed -> Result.retry()
        }
    }
}
