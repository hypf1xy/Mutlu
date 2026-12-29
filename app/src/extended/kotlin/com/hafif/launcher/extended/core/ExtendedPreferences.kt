package com.hafif.launcher.extended.core

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.hafif.launcher.extended.overlay.OverlayEdge
import com.hafif.launcher.extended.overlay.OverlayGeometry
import com.hafif.launcher.extended.overlay.OverlayPosition
import com.hafif.launcher.extended.overlay.OverlayToggles
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface ExtendedKeyValueStore {
    fun getString(key: String, default: String? = null): String?
    fun putString(key: String, value: String?)
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getInt(key: String, default: Int): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, default: Long): Long
    fun putLong(key: String, value: Long)
}

internal class SharedPrefsKeyValueStore(context: Context) : ExtendedKeyValueStore {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getString(key: String, default: String?): String? = prefs.getString(key, default)
    override fun putString(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }

    override fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)
    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun getInt(key: String, default: Int): Int = prefs.getInt(key, default)
    override fun putInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    override fun getLong(key: String, default: Long): Long = prefs.getLong(key, default)
    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }

    companion object {
        const val PREFS_NAME = "mutlu_extended_prefs"
    }
}

internal interface TokenCipher {
    fun encrypt(plain: String): String
    fun decrypt(encoded: String): String?
}

internal object AndroidKeystoreTokenCipher : TokenCipher {
    private const val KEY_ALIAS = "mutlu_extended_mcp_token_aes"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ct, 0, combined, iv.size, ct.size)
        return Base64.getEncoder().encodeToString(combined)
    }

    override fun decrypt(encoded: String): String? = runCatching {
        val combined = Base64.getDecoder().decode(encoded)
        if (combined.size <= IV_BYTES) return null
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ct = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrNull()
}

internal class TokenVault(
    private val store: ExtendedKeyValueStore,
    private val cipher: TokenCipher,
    private val random: SecureRandom = SecureRandom(),
) {
    private val lock = Any()

    @Volatile
    private var cachedToken: String? = null

    fun peekToken(): String? = synchronized(lock) {
        cachedToken?.let { return it }
        val encoded = store.getString(KEY_MCP_TOKEN_ENC) ?: return null
        val decrypted = cipher.decrypt(encoded)?.takeIf { it.isNotBlank() }
        cachedToken = decrypted
        decrypted
    }

    fun getOrCreateToken(): String = synchronized(lock) {
        peekToken() ?: rotateTokenLocked()
    }

    fun rotateToken(): String = synchronized(lock) {
        rotateTokenLocked()
    }

    fun revokeToken() = synchronized(lock) {
        cachedToken = null
        store.putString(KEY_MCP_TOKEN_ENC, null)
    }

    fun verifyBearerToken(candidate: String?): Boolean {
        if (candidate.isNullOrBlank()) return false
        val expected = peekToken() ?: return false
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            candidate.toByteArray(Charsets.UTF_8),
        )
    }

    private fun rotateTokenLocked(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        store.putString(KEY_MCP_TOKEN_ENC, cipher.encrypt(token))
        cachedToken = token
        return token
    }

    companion object {
        private const val KEY_MCP_TOKEN_ENC = "mcp_token_enc"
    }
}

internal class ExtendedPreferences(
    private val store: ExtendedKeyValueStore,
    val tokenVault: TokenVault,
) {
    var updateCheckEnabled: Boolean
        get() = store.getBoolean("update_check_enabled", true)
        set(value) = store.putBoolean("update_check_enabled", value)

    var updateEtag: String?
        get() = store.getString("update_etag")
        set(value) = store.putString("update_etag", value)

    var updateLastCheckMs: Long
        get() = store.getLong("update_last_check_ms", 0L)
        set(value) = store.putLong("update_last_check_ms", value)

    var updateLatestVersion: String?
        get() = store.getString("update_latest_version")
        set(value) = store.putString("update_latest_version", value)

    var updateReleaseUrl: String?
        get() = store.getString("update_release_url")
        set(value) = store.putString("update_release_url", value)

    var updateReleaseNotes: String?
        get() = store.getString("update_release_notes")
        set(value) = store.putString("update_release_notes", value)

    var updateDismissedVersion: String?
        get() = store.getString("update_dismissed_version")
        set(value) = store.putString("update_dismissed_version", value)

    var weatherEnabled: Boolean
        get() = store.getBoolean("weather_enabled", false)
        set(value) = store.putBoolean("weather_enabled", value)

    var weatherCityName: String?
        get() = store.getString("weather_city_name")
        set(value) = store.putString("weather_city_name", value)

    var weatherLat: Double?
        get() = store.getString("weather_lat")?.toDoubleOrNull()
        set(value) = store.putString("weather_lat", value?.toString())

    var weatherLon: Double?
        get() = store.getString("weather_lon")?.toDoubleOrNull()
        set(value) = store.putString("weather_lon", value?.toString())

    var weatherTimezone: String?
        get() = store.getString("weather_timezone")
        set(value) = store.putString("weather_timezone", value)

    var weatherUseFahrenheit: Boolean
        get() = store.getBoolean("weather_use_fahrenheit", false)
        set(value) = store.putBoolean("weather_use_fahrenheit", value)

    var weatherCacheJson: String?
        get() = store.getString("weather_cache_json")
        set(value) = store.putString("weather_cache_json", value)

    var weatherCacheTimestampMs: Long
        get() = store.getLong("weather_cache_ts_ms", 0L)
        set(value) = store.putLong("weather_cache_ts_ms", value)

    var mediaPlayerEnabled: Boolean
        get() = store.getBoolean("media_player_enabled", false)
        set(value) = store.putBoolean("media_player_enabled", value)

    var mcpEnabled: Boolean
        get() = store.getBoolean("mcp_enabled", false)
        set(value) = store.putBoolean("mcp_enabled", value)

    var mcpConsentGiven: Boolean
        get() = store.getBoolean("mcp_consent_given", false)
        set(value) = store.putBoolean("mcp_consent_given", value)

    var mcpPort: Int
        get() = store.getInt("mcp_port", DEFAULT_MCP_PORT).takeIf { it in MIN_MCP_PORT..MAX_MCP_PORT }
            ?: DEFAULT_MCP_PORT
        set(value) {
            require(value in MIN_MCP_PORT..MAX_MCP_PORT) { "MCP port must be in $MIN_MCP_PORT..$MAX_MCP_PORT" }
            store.putInt("mcp_port", value)
        }

    // Device-local system overlay preferences (never exported in .lcfg backups).
    var overlayConsentGiven: Boolean
        get() = store.getBoolean(KEY_OVERLAY_CONSENT, false)
        set(value) = store.putBoolean(KEY_OVERLAY_CONSENT, value)

    var overlayDynamicIslandEnabled: Boolean
        get() = store.getBoolean(KEY_OVERLAY_DYNAMIC_ISLAND, false)
        set(value) = store.putBoolean(KEY_OVERLAY_DYNAMIC_ISLAND, value)

    var overlayAssistiveTouchEnabled: Boolean
        get() = store.getBoolean(KEY_OVERLAY_ASSISTIVE_TOUCH, false)
        set(value) = store.putBoolean(KEY_OVERLAY_ASSISTIVE_TOUCH, value)

    var overlayNotificationBubbleEnabled: Boolean
        get() = store.getBoolean(KEY_OVERLAY_NOTIFICATION_BUBBLE, false)
        set(value) = store.putBoolean(KEY_OVERLAY_NOTIFICATION_BUBBLE, value)

    var overlayAssistiveEdge: OverlayEdge
        get() = OverlayEdge.fromStorage(store.getString(KEY_OVERLAY_ASSISTIVE_EDGE))
        set(value) = store.putString(KEY_OVERLAY_ASSISTIVE_EDGE, value.storageValue())

    var overlayAssistiveYPercent: Int
        get() = OverlayGeometry.clampYPercent(
            store.getInt(KEY_OVERLAY_ASSISTIVE_Y_PERCENT, OverlayGeometry.DEFAULT_Y_PERCENT),
        )
        set(value) = store.putInt(KEY_OVERLAY_ASSISTIVE_Y_PERCENT, OverlayGeometry.clampYPercent(value))

    var overlayBubbleEdge: OverlayEdge
        get() = OverlayEdge.fromStorage(store.getString(KEY_OVERLAY_BUBBLE_EDGE))
        set(value) = store.putString(KEY_OVERLAY_BUBBLE_EDGE, value.storageValue())

    var overlayBubbleYPercent: Int
        get() = OverlayGeometry.clampYPercent(
            store.getInt(KEY_OVERLAY_BUBBLE_Y_PERCENT, OverlayGeometry.DEFAULT_BUBBLE_Y_PERCENT),
        )
        set(value) = store.putInt(KEY_OVERLAY_BUBBLE_Y_PERCENT, OverlayGeometry.clampYPercent(value))

    var overlayToggles: OverlayToggles
        get() = OverlayToggles(
            dynamicIsland = overlayDynamicIslandEnabled,
            assistiveTouch = overlayAssistiveTouchEnabled,
            notificationBubble = overlayNotificationBubbleEnabled,
        )
        set(value) {
            overlayDynamicIslandEnabled = value.dynamicIsland
            overlayAssistiveTouchEnabled = value.assistiveTouch
            overlayNotificationBubbleEnabled = value.notificationBubble
        }

    fun overlayAssistivePosition(): OverlayPosition =
        OverlayGeometry.sanitize(OverlayPosition(overlayAssistiveEdge, overlayAssistiveYPercent))

    fun setOverlayAssistivePosition(position: OverlayPosition) {
        val safe = OverlayGeometry.sanitize(position)
        overlayAssistiveEdge = safe.edge
        overlayAssistiveYPercent = safe.yFractionPercent
    }

    fun overlayBubblePosition(): OverlayPosition =
        OverlayGeometry.sanitize(OverlayPosition(overlayBubbleEdge, overlayBubbleYPercent))

    fun setOverlayBubblePosition(position: OverlayPosition) {
        val safe = OverlayGeometry.sanitize(position)
        overlayBubbleEdge = safe.edge
        overlayBubbleYPercent = safe.yFractionPercent
    }

    companion object {
        const val DEFAULT_MCP_PORT = 47821
        const val MIN_MCP_PORT = 1024
        const val MAX_MCP_PORT = 65535

        const val KEY_OVERLAY_CONSENT = "overlay_consent_given"
        const val KEY_OVERLAY_DYNAMIC_ISLAND = "overlay_dynamic_island_enabled"
        const val KEY_OVERLAY_ASSISTIVE_TOUCH = "overlay_assistive_touch_enabled"
        const val KEY_OVERLAY_NOTIFICATION_BUBBLE = "overlay_notification_bubble_enabled"
        const val KEY_OVERLAY_ASSISTIVE_EDGE = "overlay_assistive_edge"
        const val KEY_OVERLAY_ASSISTIVE_Y_PERCENT = "overlay_assistive_y_percent"
        const val KEY_OVERLAY_BUBBLE_EDGE = "overlay_bubble_edge"
        const val KEY_OVERLAY_BUBBLE_Y_PERCENT = "overlay_bubble_y_percent"
    }
}
