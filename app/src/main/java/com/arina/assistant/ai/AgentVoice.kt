package com.arina.assistant.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Lets a helper agent speak in its own voice (Gemini voice name, or Cartesia / Fish voice id). Blocking until it has finished speaking; call off the main thread. */
object AgentVoice {
    @Volatile private var track: AudioTrack? = null
    private val J = "application/json".toMediaType()

    private fun geminiPcm(key: String, voice: String, text: String): ByteArray {
        val body = JSONObject()
            .put("contents", org.json.JSONArray().put(JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", text)))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", org.json.JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice.ifBlank { "Puck" })))))
        val req = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent")
            .header("x-goog-api-key", key.trim()).post(body.toString().toRequestBody(J)).build()
        Gateway.client.newCall(req).execute().use { r ->
            val t = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            val d = JSONObject(t).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData").getString("data")
            return Base64.decode(d, Base64.DEFAULT)
        }
    }

    /** Fetches the audio for [text] in the agent's voice. provider: gemini (voice = voice name), cartesia or fish (voice = voice id). Null if it could not. */
    fun fetch(provider: String, key: String, voice: String, model: String, text: String): ByteArray? {
        if (key.isBlank() || (provider != "gemini" && voice.isBlank())) return null
        return try {
            val lang = if (text.any { it in '\u0980'..'\u09FF' }) "bn" else "en"
            val pcm = if (provider == "gemini") geminiPcm(key, voice, text.take(600))
            else {
                var out: ByteArray? = null
                for (m in if (provider == "cartesia" && model.isBlank()) listOf("", "sonic-3") else listOf(model)) {
                    out = Gateway.client.newCall(DirectVoice.request(provider, key, text.take(500), voice, m, lang)).execute().use { r ->
                        if (r.isSuccessful) r.body?.bytes() else null
                    }
                    if (out != null) break
                }
                out ?: ByteArray(0)
            }
            if (pcm.isEmpty()) null else pcm
        } catch (e: Exception) { null }
    }

    /** Plays raw 24 kHz audio and blocks until it is finished (or stop() is called). */
    fun play(pcm: ByteArray) {
        try {
            stop()
            val frames = pcm.size / 2
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(pcm.size, 4096)).setTransferMode(AudioTrack.MODE_STATIC).build()
            t.write(pcm, 0, pcm.size)
            track = t
            t.play()
            val end = System.currentTimeMillis() + frames * 1000L / 24000 + 400
            while (track === t && System.currentTimeMillis() < end && t.playbackHeadPosition < frames) Thread.sleep(80)
        } catch (e: Exception) { }
    }

    /** Returns "" when it spoke, or a short reason. */
    fun say(provider: String, key: String, voice: String, model: String, text: String): String {
        if (key.isBlank()) return "no key"
        val pcm = fetch(provider, key, voice, model, text) ?: return "no audio"
        play(pcm)
        return ""
    }

    @Volatile private var working: Thread? = null

    /** A soft repeating "working on it" blip until stopWorking(). */
    @Synchronized fun startWorking() {
        stopWorking()
        val th = Thread {
            var t: AudioTrack? = null
            try {
                val rate = 24000
                val blip = ShortArray(rate * 70 / 1000) { i ->
                    val env = Math.sin(Math.PI * i / (rate * 70 / 1000)).toFloat()
                    (Math.sin(2 * Math.PI * 760 * i / rate) * env * 3800).toInt().toShort()
                }
                val gap = ShortArray(rate * 420 / 1000)
                t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(8192).setTransferMode(AudioTrack.MODE_STREAM).build()
                t.play()
                while (!Thread.currentThread().isInterrupted) { t.write(blip, 0, blip.size); t.write(gap, 0, gap.size) }
            } catch (e: Exception) { }
            runCatching { t?.stop(); t?.release() }
        }
        th.isDaemon = true
        working = th
        th.start()
    }

    @Synchronized fun stopWorking() { working?.interrupt(); working = null }

    fun stop() { val t = track; track = null; runCatching { t?.stop(); t?.release() } }
}
