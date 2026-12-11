package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persists the user's YouTube Music session cookies and chosen YT Music channel/brand profile
 * sealed with an Android Keystore AES-GCM key, remembering the previously used YT Music profile
 * across sign-ins and account switches.
 */
class YouTubeMusicAccountStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSession(session: YtmAccountSession, firebaseUid: String = session.linkedFirebaseUid) {
        val normalized = session.copy(
            linkedFirebaseUid = firebaseUid,
            updatedAtMs = if (session.updatedAtMs > 0L) session.updatedAtMs else System.currentTimeMillis()
        )
        val encoded = sealString(serializeSession(normalized).toString()) ?: return
        prefs.edit().apply {
            putString(KEY_LAST_USED_SESSION, encoded)
            if (firebaseUid.isNotBlank()) {
                putString("$KEY_UID_PREFIX$firebaseUid", encoded)
            }
            normalized.activeProfile?.email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { email ->
                putString("$KEY_EMAIL_PREFIX$email", encoded)
            }
            apply()
        }
    }

    fun loadPreferredSession(
        firebaseUid: String,
        firebaseEmail: String? = null
    ): YtmAccountSession? {
        val uidKey = if (firebaseUid.isNotBlank()) prefs.getString("$KEY_UID_PREFIX$firebaseUid", null) else null
        val emailKey = firebaseEmail?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let {
            prefs.getString("$KEY_EMAIL_PREFIX$it", null)
        }
        val lastUsedKey = prefs.getString(KEY_LAST_USED_SESSION, null)

        val candidates = listOfNotNull(uidKey, emailKey, lastUsedKey)
        for (raw in candidates) {
            val decoded = unsealString(raw) ?: continue
            val parsed = runCatching { deserializeSession(JSONObject(decoded)) }.getOrNull()
            if (parsed != null && parsed.isSignedIn) {
                return parsed
            }
        }

        // Fall back to live WebView CookieManager session if cookies exist from an earlier login
        val webCookie = readWebViewMusicCookies() ?: return null
        val sapisid = YouTubeApiService.extractSapisidFromCookie(webCookie) ?: return null
        // Preserve any previously chosen profile/pageId metadata if stored
        val previousMeta = listOfNotNull(uidKey, emailKey, lastUsedKey)
            .firstNotNullOfOrNull { raw ->
                unsealString(raw)?.let { s ->
                    runCatching { deserializeSession(JSONObject(s)) }.getOrNull()
                }
            }
        return YtmAccountSession(
            cookieHeader = webCookie,
            sapisid = sapisid,
            pageId = previousMeta?.pageId,
            authUser = previousMeta?.authUser ?: "0",
            activeProfile = previousMeta?.activeProfile,
            availableProfiles = previousMeta?.availableProfiles.orEmpty(),
            linkedFirebaseUid = firebaseUid,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun readWebViewMusicCookies(): String? {
        return runCatching {
            val cm = CookieManager.getInstance()
            val ytm = cm.getCookie("https://music.youtube.com").orEmpty()
            val yt = cm.getCookie("https://www.youtube.com").orEmpty()
            mergeCookieHeaders(ytm, yt).takeIf {
                YouTubeApiService.extractSapisidFromCookie(it) != null
            }
        }.getOrNull()
    }

    fun clearSession(firebaseUid: String, clearWebCookies: Boolean = false) {
        prefs.edit().apply {
            remove(KEY_LAST_USED_SESSION)
            if (firebaseUid.isNotBlank()) {
                remove("$KEY_UID_PREFIX$firebaseUid")
            }
            apply()
        }
        if (clearWebCookies) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
        }
    }

    private fun serializeSession(session: YtmAccountSession): JSONObject {
        return JSONObject().apply {
            put("cookieHeader", session.cookieHeader)
            put("sapisid", session.sapisid)
            session.pageId?.let { put("pageId", it) }
            put("authUser", session.authUser)
            put("linkedFirebaseUid", session.linkedFirebaseUid)
            put("updatedAtMs", session.updatedAtMs)
            session.activeProfile?.let { put("activeProfile", serializeProfile(it)) }
            put(
                "availableProfiles",
                JSONArray().apply {
                    session.availableProfiles.forEach { put(serializeProfile(it)) }
                }
            )
        }
    }

    private fun serializeProfile(profile: YtmAccountProfile): JSONObject {
        return JSONObject().apply {
            put("name", profile.name)
            put("handle", profile.handle)
            put("email", profile.email)
            put("avatarUrl", profile.avatarUrl)
            profile.pageId?.let { put("pageId", it) }
            put("authUser", profile.authUser)
            put("isSelected", profile.isSelected)
        }
    }

    private fun deserializeSession(json: JSONObject): YtmAccountSession {
        val activeObj = json.optJSONObject("activeProfile")
        val availArr = json.optJSONArray("availableProfiles")
        val avail = buildList {
            if (availArr != null) {
                for (i in 0 until availArr.length()) {
                    availArr.optJSONObject(i)?.let { add(deserializeProfile(it)) }
                }
            }
        }
        return YtmAccountSession(
            cookieHeader = json.optString("cookieHeader"),
            sapisid = json.optString("sapisid"),
            pageId = json.optString("pageId").takeIf { it.isNotBlank() },
            authUser = json.optString("authUser", "0").ifBlank { "0" },
            activeProfile = activeObj?.let(::deserializeProfile),
            availableProfiles = avail,
            linkedFirebaseUid = json.optString("linkedFirebaseUid"),
            updatedAtMs = json.optLong("updatedAtMs", 0L)
        )
    }

    private fun deserializeProfile(json: JSONObject): YtmAccountProfile {
        return YtmAccountProfile(
            name = json.optString("name").ifBlank { "YouTube Music Listener" },
            handle = json.optString("handle"),
            email = json.optString("email"),
            avatarUrl = json.optString("avatarUrl"),
            pageId = json.optString("pageId").takeIf { it.isNotBlank() },
            authUser = json.optString("authUser", "0").ifBlank { "0" },
            isSelected = json.optBoolean("isSelected", false)
        )
    }

    private fun sealString(plain: String): String? {
        return runCatching {
            val key = getOrCreateSecretKey()
            if (key != null) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
                "v2:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                    Base64.encodeToString(encrypted, Base64.NO_WRAP)
            } else {
                "v1:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }
        }.getOrElse {
            "v1:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
    }

    private fun unsealString(encoded: String): String? {
        return runCatching {
            when {
                encoded.startsWith("v2:") -> {
                    val parts = encoded.removePrefix("v2:").split(":")
                    if (parts.size != 2) return null
                    val key = getOrCreateSecretKey() ?: return null
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherText), Charsets.UTF_8)
                }
                encoded.startsWith("v1:") -> {
                    val raw = Base64.decode(encoded.removePrefix("v1:"), Base64.NO_WRAP)
                    String(raw, Charsets.UTF_8)
                }
                else -> encoded
            }
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "sonora_ytm_account_store"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "sonora_ytm_session_aes"
        private const val KEY_LAST_USED_SESSION = "ytm_session_last_used"
        private const val KEY_UID_PREFIX = "ytm_session_uid_"
        private const val KEY_EMAIL_PREFIX = "ytm_session_email_"

        fun mergeCookieHeaders(primary: String, secondary: String): String {
            val map = linkedMapOf<String, String>()
            for (source in listOf(secondary, primary)) {
                source.split(";")
                    .map { it.trim() }
                    .filter { it.contains("=") }
                    .forEach { pair ->
                        val eq = pair.indexOf('=')
                        val k = pair.substring(0, eq).trim()
                        val v = pair.substring(eq + 1).trim()
                        if (k.isNotEmpty()) map[k] = v
                    }
            }
            return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }
    }
}
