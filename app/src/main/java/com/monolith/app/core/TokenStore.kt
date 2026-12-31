package com.monolith.app.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Sınırsız sayıda GitHub hesabını Android Keystore (AES-256-GCM) ile şifreleyerek saklar.
 * Önceki tek veya 2 hesaplı kayıtları otomatik olarak taşır.
 */
class TokenStore(context: Context) {

    data class AccountEntry(
        val username: String,
        val encToken: String,
        val iv: String
    )

    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "monolith_vault"
        private const val KEY_ALIAS = "monolith_pat_aes_key"

        private const val LEGACY_TOKEN_ENC = "pat_enc"
        private const val LEGACY_TOKEN_IV = "pat_iv"
        private const val LEGACY_USERNAME = "gh_user"

        private const val PREF_ACCOUNTS_JSON = "accounts_list_json"
        private const val PREF_ACTIVE_USER = "active_account_username"

        private const val PREF_TRACKED = "tracked_repos"
        private const val PREF_COLOR_THEME = "color_theme"
        private const val PREF_AUTO_INSTALL = "auto_install"
        private const val PREF_SAVE_STORAGE = "save_storage"
        private const val PREF_CUSTOM_PICKER = "custom_picker"
        private const val PREF_SHOW_RELEASES = "show_releases"
        private const val PREF_SHARP_CORNERS = "sharp_corners"
        private const val PREF_ANIMATIONS = "animations_enabled"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }

    init {
        migrateLegacyAccountsIfNeeded()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun migrateLegacyAccountsIfNeeded() {
        val existing = loadAccountsRaw()
        if (existing.isNotEmpty()) return

        val migrated = mutableListOf<AccountEntry>()
        listOf(
            Triple(LEGACY_TOKEN_ENC, LEGACY_TOKEN_IV, LEGACY_USERNAME),
            Triple("pat_enc_1", "pat_iv_1", "gh_user_1")
        ).forEach { (eK, iK, uK) ->
            val enc = prefs.getString(eK, null)
            val iv = prefs.getString(iK, null)
            val user = prefs.getString(uK, null)
            if (!enc.isNullOrBlank() && !iv.isNullOrBlank() && !user.isNullOrBlank()) {
                migrated.add(AccountEntry(username = user, encToken = enc, iv = iv))
            }
        }
        if (migrated.isNotEmpty()) {
            saveAccountsRaw(migrated)
            prefs.edit().putString(PREF_ACTIVE_USER, migrated.first().username).apply()
        }
    }

    private fun loadAccountsRaw(): MutableList<AccountEntry> {
        val raw = prefs.getString(PREF_ACCOUNTS_JSON, "[]") ?: "[]"
        val list = mutableListOf<AccountEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val u = o.optString("u", "")
                val e = o.optString("e", "")
                val iv = o.optString("iv", "")
                if (u.isNotBlank() && e.isNotBlank() && iv.isNotBlank()) {
                    list.add(AccountEntry(u, e, iv))
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun saveAccountsRaw(list: List<AccountEntry>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("u", a.username)
                put("e", a.encToken)
                put("iv", a.iv)
            })
        }
        prefs.edit().putString(PREF_ACCOUNTS_JSON, arr.toString()).apply()
    }

    fun getAccountUsernames(): List<String> = loadAccountsRaw().map { it.username }

    fun saveToken(token: String, username: String) {
        val cleaned = token.trim()
        val user = username.trim()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
        val encB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)

        val list = loadAccountsRaw().filterNot { it.username.equals(user, ignoreCase = true) }.toMutableList()
        list.add(AccountEntry(user, encB64, ivB64))
        saveAccountsRaw(list)
        prefs.edit().putString(PREF_ACTIVE_USER, user).apply()
    }

    fun setActiveAccount(username: String) {
        prefs.edit().putString(PREF_ACTIVE_USER, username).apply()
    }

    fun getUsername(): String? {
        val list = loadAccountsRaw()
        if (list.isEmpty()) return null
        val active = prefs.getString(PREF_ACTIVE_USER, null)
        return list.find { it.username.equals(active, ignoreCase = true) }?.username
            ?: list.first().username
    }

    fun getToken(): String? {
        val list = loadAccountsRaw()
        if (list.isEmpty()) return null
        val activeUser = getUsername() ?: return null
        val entry = list.find { it.username.equals(activeUser, ignoreCase = true) } ?: return null
        return try {
            val enc = Base64.decode(entry.encToken, Base64.NO_WRAP)
            val iv = Base64.decode(entry.iv, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(enc), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun hasToken(): Boolean = !getToken().isNullOrBlank()

    fun removeAccount(username: String) {
        val list = loadAccountsRaw().filterNot { it.username.equals(username, ignoreCase = true) }
        saveAccountsRaw(list)
        val current = prefs.getString(PREF_ACTIVE_USER, null)
        if (current.equals(username, ignoreCase = true)) {
            prefs.edit().putString(PREF_ACTIVE_USER, list.firstOrNull()?.username).apply()
        }
    }

    fun clearToken() {
        getUsername()?.let { removeAccount(it) }
    }

    fun getTrackedRepos(): List<String> {
        val raw = prefs.getString(PREF_TRACKED, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addTrackedRepo(fullName: String) {
        val normalized = fullName.trim()
        if (normalized.isEmpty() || !normalized.contains("/")) return
        val current = getTrackedRepos().toMutableList()
        if (!current.contains(normalized)) {
            current.add(0, normalized)
            saveTrackedRepos(current)
        }
    }

    fun removeTrackedRepo(fullName: String) {
        val current = getTrackedRepos().filterNot { it.equals(fullName, ignoreCase = true) }
        saveTrackedRepos(current)
    }

    fun isColorTheme(): Boolean = prefs.getBoolean(PREF_COLOR_THEME, false)

    fun setColorTheme(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_COLOR_THEME, enabled).apply()
    }

    fun isAutoInstall(): Boolean = prefs.getBoolean(PREF_AUTO_INSTALL, true)

    fun setAutoInstall(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_AUTO_INSTALL, enabled).apply()
    }

    fun isSaveToStorage(): Boolean = prefs.getBoolean(PREF_SAVE_STORAGE, true)

    fun setSaveToStorage(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_SAVE_STORAGE, enabled).apply()
    }

    fun isUseCustomPicker(): Boolean = prefs.getBoolean(PREF_CUSTOM_PICKER, true)

    fun setUseCustomPicker(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_CUSTOM_PICKER, enabled).apply()
    }

    fun isShowReleasesTab(): Boolean = prefs.getBoolean(PREF_SHOW_RELEASES, false)

    fun setShowReleasesTab(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_SHOW_RELEASES, enabled).apply()
    }

    fun isSharpCorners(): Boolean = prefs.getBoolean(PREF_SHARP_CORNERS, true)

    fun setSharpCorners(sharp: Boolean) {
        prefs.edit().putBoolean(PREF_SHARP_CORNERS, sharp).apply()
    }

    fun isAnimationsEnabled(): Boolean = prefs.getBoolean(PREF_ANIMATIONS, true)

    fun setAnimationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_ANIMATIONS, enabled).apply()
    }

    private fun saveTrackedRepos(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(PREF_TRACKED, arr.toString()).apply()
    }
}
