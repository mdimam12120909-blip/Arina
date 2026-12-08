package com.arina.assistant.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Lets a helper agent speak in its own voice (ElevenLabs, Cartesia or Fish Audio, the person's own key). Blocking; call off the main thread. */
object AgentVoice {
    @Volatile private var track: AudioTrack? = null

    /** Returns "" when it spoke, or a short reason. */
    fun say(provider: String, key: String, voice: String, model: String, text: String): String {
        if (key.isBlank() || voice.isBlank()) return "no voice set"
        return try {
            stop()
            val lang = if (text.any { it in 'ঀ'..'৿' }) "bn" else "en"
            val pcm = Gateway.client.newCall(DirectVoice.request(provider, key, text.take(500), voice, model, lang)).execute().use { r ->
                if (!r.isSuccessful) return "HTTP ${r.code}"
                r.body?.bytes() ?: ByteArray(0)
            }
            if (pcm.isEmpty()) return "empty audio"
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(pcm.size, 4096)).setTransferMode(AudioTrack.MODE_STATIC).build()
            t.write(pcm, 0, pcm.size)
            track = t
            t.play()
            ""
        } catch (e: Exception) { e.message?.take(100) ?: "failed" }
    }

    fun stop() { runCatching { track?.stop(); track?.release() }; track = null }
}
