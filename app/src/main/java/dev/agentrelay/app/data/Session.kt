package dev.agentrelay.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The paired hub and the phone token. The token is encrypted with a key that never leaves the Android Keystore. */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("relay", Context.MODE_PRIVATE)

    val hub: String? get() = prefs.getString("hub", null)
    val token: String? get() = prefs.getString("token", null)?.let { runCatching { decrypt(it) }.getOrNull() }
    val paired: Boolean get() = hub != null && token != null

    var lastProject: String?
        get() = prefs.getString("last_project", null)
        set(value) = prefs.edit().putString("last_project", value).apply()
    var notifications: Boolean
        get() = prefs.getBoolean("notifications", true)
        set(value) = prefs.edit().putBoolean("notifications", value).apply()
    var push: Boolean
        get() = prefs.getBoolean("push", false)
        set(value) = prefs.edit().putBoolean("push", value).apply()
    var pushEndpoint: String?
        get() = prefs.getString("push_endpoint", null)
        set(value) = prefs.edit().putString("push_endpoint", value).apply()
    var pushProblem: String?
        get() = prefs.getString("push_problem", null)
        set(value) = prefs.edit().putString("push_problem", value).apply()
    var seen: Set<String>
        get() = prefs.getStringSet("seen", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("seen", value).apply()

    fun save(hub: String, token: String) {
        prefs.edit().putString("hub", hub).putString("token", encrypt(token)).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build())
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(plain.toByteArray())
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val raw = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        }
        return String(cipher.doFinal(raw, 12, raw.size - 12))
    }

    private companion object {
        const val ALIAS = "relay_phone_token"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
