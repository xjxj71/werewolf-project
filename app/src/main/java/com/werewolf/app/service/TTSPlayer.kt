package com.werewolf.app.service

import android.media.MediaPlayer
import com.werewolf.ai.ApiConfig
import com.werewolf.ai.TTSClient
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TTS 语音播放服务
 * 调用 TTS API 获取音频 → 写入临时文件 → MediaPlayer 播放
 */
@Singleton
class TTSPlayer @Inject constructor(
    private val ttsClient: TTSClient,
    private val apiConfig: ApiConfig
) {
    private var mediaPlayer: MediaPlayer? = null
    private var tempFile: File? = null

    fun speak(text: String, voiceId: String = "default"): Boolean {
        if (!apiConfig.isTtsConfigured()) return false
        if (text.isBlank()) return false
        return try {
            stop()
            val input = if (text.length > 200) text.substring(0, 200) else text
            val audioBytes = ttsClient.synthesize(input, voiceId)
            if (audioBytes == null || audioBytes.isEmpty()) return false
            val file = File.createTempFile("tts_", ".mp3")
            FileOutputStream(file).use { it.write(audioBytes) }
            tempFile = file
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { mp -> mp.release(); cleanup() }
                start()
            }
            true
        } catch (_: Exception) { false }
    }

    fun speakAsync(text: String, voiceId: String = "default", onDone: ((Boolean) -> Unit)? = null) {
        Thread { val ok = speak(text, voiceId); onDone?.invoke(ok) }.start()
    }

    fun stop() {
        try { mediaPlayer?.let { if (it.isPlaying) it.stop(); it.release() } } catch (_: Exception) {}
        mediaPlayer = null; cleanup()
    }

    fun isPlaying() = mediaPlayer?.isPlaying == true

    fun release() = stop()

    private fun cleanup() { tempFile?.delete(); tempFile = null }
}
