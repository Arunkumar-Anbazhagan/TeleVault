package com.televault.core.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.televault.core.common.util.StructuredLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class SecureCredentialStorage internal constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") dummy: Any?
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, null)

    constructor() : this(null, null)

    private val inMemoryPrefs: MutableMap<String, String> = mutableMapOf()

    private val encryptedPrefs: SharedPreferences? by lazy {
        if (context == null) null else {
            try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()

                EncryptedSharedPreferences.create(
                    context,
                    "televault_secure_creds",
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                StructuredLogger.e("SecureCredentialStorage", "Failed to init EncryptedSharedPreferences: ${e.message}", e)
                null
            }
        }
    }

    open fun saveGitHubPat(pat: String) {
        if (encryptedPrefs != null) {
            encryptedPrefs?.edit()?.putString(KEY_GITHUB_PAT, pat)?.apply()
        } else {
            inMemoryPrefs[KEY_GITHUB_PAT] = pat
        }
    }

    open fun getGitHubPat(): String? {
        return encryptedPrefs?.getString(KEY_GITHUB_PAT, null) ?: inMemoryPrefs[KEY_GITHUB_PAT]
    }

    open fun clearGitHubPat() {
        encryptedPrefs?.edit()?.remove(KEY_GITHUB_PAT)?.apply()
        inMemoryPrefs.remove(KEY_GITHUB_PAT)
    }

    open fun saveGistId(gistId: String) {
        if (encryptedPrefs != null) {
            encryptedPrefs?.edit()?.putString(KEY_GIST_ID, gistId)?.apply()
        } else {
            inMemoryPrefs[KEY_GIST_ID] = gistId
        }
    }

    open fun getGistId(): String? {
        return encryptedPrefs?.getString(KEY_GIST_ID, null) ?: inMemoryPrefs[KEY_GIST_ID]
    }

    open fun clearGistId() {
        encryptedPrefs?.edit()?.remove(KEY_GIST_ID)?.apply()
        inMemoryPrefs.remove(KEY_GIST_ID)
    }

    companion object {
        private const val KEY_GITHUB_PAT = "github_pat"
        private const val KEY_GIST_ID = "televault_gist_id"
    }
}
