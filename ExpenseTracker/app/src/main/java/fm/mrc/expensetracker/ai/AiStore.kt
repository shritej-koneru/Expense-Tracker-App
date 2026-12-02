package fm.mrc.expensetracker.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ALIAS = "expense_tracker_ai_keys"
private const val IV_BYTES = 12

/**
 * AI settings on the phone. API keys are encrypted with a key held by the Android Keystore,
 * so the stored file alone does not reveal them. This file is excluded from backups, and keys
 * are never part of the app's own backup file.
 */
class AiStore(context: Context) {
    private val prefs = context.getSharedPreferences("ai_settings", Context.MODE_PRIVATE)

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    /** Null when there is no key, or it can no longer be decrypted. */
    fun apiKey(provider: AiProvider): String? = runCatching {
        val stored = prefs.getString("key_${provider.name}", null) ?: return null
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrNull()

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    fun save(provider: AiProvider, apiKey: String, connection: Connection) {
        prefs.edit()
            .putString("key_${provider.name}", encrypt(apiKey))
            .putString("model_${provider.name}", connection.model)
            .putString("models_${provider.name}", connection.models.joinToString("\n"))
            .apply()
    }

    fun setModel(provider: AiProvider, model: String) {
        prefs.edit().putString("model_${provider.name}", model).apply()
    }

    fun model(provider: AiProvider): String? = prefs.getString("model_${provider.name}", null)

    fun models(provider: AiProvider): List<String> =
        prefs.getString("models_${provider.name}", null)?.split("\n").orEmpty()

    fun remove(provider: AiProvider) {
        prefs.edit()
            .remove("key_${provider.name}")
            .remove("model_${provider.name}")
            .remove("models_${provider.name}")
            .apply()
    }

    var active: AiProvider?
        get() = AiProvider.values().firstOrNull { it.name == prefs.getString("active", null) }
        set(value) = prefs.edit().putString("active", value?.name).apply()

    var autoCategorise: Boolean
        get() = prefs.getBoolean("auto_categorise", true)
        set(value) = prefs.edit().putBoolean("auto_categorise", value).apply()

    var mode: ProcessingMode
        get() = ProcessingMode.values().firstOrNull { it.name == prefs.getString("mode", null) } ?: ProcessingMode.HYBRID
        set(value) = prefs.edit().putString("mode", value.name).apply()

    var askBeforeCloud: Boolean
        get() = prefs.getBoolean("ask_before_cloud", false)
        set(value) = prefs.edit().putBoolean("ask_before_cloud", value).apply()

    var localRequests: Int
        get() = prefs.getInt("local_requests", 0)
        set(value) = prefs.edit().putInt("local_requests", value).apply()

    var cloudRequests: Int
        get() = prefs.getInt("cloud_requests", 0)
        set(value) = prefs.edit().putInt("cloud_requests", value).apply()

    /** Past chats, words only. Like memories, kept in this file and out of backups. */
    var chats: List<SavedChat>
        get() = decodeChats(prefs.getString("chats", null))
        set(value) = prefs.edit().putString("chats", encodeChats(value)).apply()

    /** Saved memories. They live in this file, which is left out of every backup. */
    var memories: List<Memory>
        get() = decodeMemories(prefs.getString("memories", null))
        set(value) = prefs.edit().putString("memories", encodeMemories(value)).apply()
}
