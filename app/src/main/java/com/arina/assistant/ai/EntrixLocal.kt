package com.arina.assistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Entrix keeps its own keys on this phone only: encrypted with a key held by the Android Keystore, never sent
 * to any server of ours. A PIN guards the Admin screen where they are typed.
 */
object EntrixLocal {
    private const val ALIAS = "entrix_local_v1"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("entrix_local", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }

    fun get(c: Context, name: String): String {
        val raw = prefs(c).getString("v_$name", null) ?: return ""
        return try {
            val b = Base64.decode(raw, Base64.NO_WRAP)
            val ci = Cipher.getInstance("AES/GCM/NoPadding")
            ci.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b.copyOfRange(0, 12)))
            String(ci.doFinal(b, 12, b.size - 12), Charsets.UTF_8)
        } catch (e: Exception) { "" }
    }

    fun put(c: Context, name: String, value: String) {
        val v = value.trim()
        if (v.isEmpty()) { prefs(c).edit().remove("v_$name").apply(); return }
        try {
            val ci = Cipher.getInstance("AES/GCM/NoPadding")
            ci.init(Cipher.ENCRYPT_MODE, key())
            val out = ci.iv + ci.doFinal(v.toByteArray(Charsets.UTF_8))
            prefs(c).edit().putString("v_$name", Base64.encodeToString(out, Base64.NO_WRAP)).apply()
        } catch (e: Exception) { }
    }

    // ---- PIN ----
    private fun hash(pin: String, salt: String) = MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    fun hasPin(c: Context) = prefs(c).getString("pin_hash", null) != null
    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(12).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs(c).edit().putString("pin_salt", salt).putString("pin_hash", hash(pin, salt)).apply()
    }
    fun checkPin(c: Context, pin: String): Boolean {
        val p = prefs(c)
        return hash(pin, p.getString("pin_salt", "").orEmpty()) == p.getString("pin_hash", null)
    }

    // ---- plain settings (not secret) ----
    fun setting(c: Context, name: String, def: String = "") = prefs(c).getString("s_$name", def) ?: def
    fun setSetting(c: Context, name: String, value: String) = prefs(c).edit().putString("s_$name", value.trim()).apply()
}

/** Speaks with the person's own ElevenLabs, Cartesia or Fish Audio key straight from the phone. All return raw 24 kHz 16-bit mono. */
object DirectVoice {
    private val J = "application/json".toMediaType()
    fun request(provider: String, key: String, text: String, voice: String, model: String, lang: String): okhttp3.Request = when (provider) {
        "eleven" -> okhttp3.Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/${voice.trim()}/stream?output_format=pcm_24000")
            .header("xi-api-key", key.trim())
            .post(org.json.JSONObject().put("text", text).put("model_id", model.ifBlank { "eleven_multilingual_v2" }).toString().toRequestBody(J)).build()
        "fish" -> okhttp3.Request.Builder()
            .url("https://api.fish.audio/v1/tts")
            .header("Authorization", "Bearer ${key.trim()}").header("model", model.ifBlank { "s1" })
            .post(org.json.JSONObject().put("text", text).put("reference_id", voice.trim()).put("format", "pcm").put("sample_rate", 24000).toString().toRequestBody(J)).build()
        else -> CartesiaDirect.request(key, text, voice, model, lang)
    }
    private fun String.toRequestBody(m: okhttp3.MediaType) = okhttp3.RequestBody.create(m, this)
}
