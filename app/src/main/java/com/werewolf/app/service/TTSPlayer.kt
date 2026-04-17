package com.werewolf.app.service

import android.media.MediaPlayer
import android.util.Log
import com.werewolf.ai.ApiConfig
import com.werewolf.ai.TTSClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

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

    fun speak(text: String, voiceId: String = "mimo_default"): Boolean {
        if (!apiConfig.isTtsReady()) {
            Log.w("TTSPlayer", "TTS 未就绪（未配置或未测试通过），跳过语音")
            return false
        }
        if (text.isBlank()) return false
        var file: File? = null
        return try {
            stop()
            val input = if (text.length > 200) text.substring(0, 200) else text
            Log.d("TTSPlayer", "请求 TTS: voice=$voiceId, text=${input.take(30)}...")
            val audioBytes = ttsClient.synthesize(input, voiceId)
            if (audioBytes == null || audioBytes.isEmpty()) {
                Log.w("TTSPlayer", "TTS 返回空数据")
                return false
            }
            Log.d("TTSPlayer", "TTS 返回 ${audioBytes.size} 字节")
            file = File.createTempFile("tts_", ".wav")
            FileOutputStream(file).use { it.write(audioBytes) }
            tempFile = file
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepareAsync()
                setOnPreparedListener { mp -> mp.start() }
                setOnCompletionListener { mp -> mp.release(); cleanup() }
                setOnErrorListener { mp, what, extra -> Log.e("TTSPlayer", "MediaPlayer 错误: what=$what extra=$extra"); mp.release(); cleanup(); true }
            }
            true
        } catch (e: Exception) {
            Log.e("TTSPlayer", "TTS 播放失败: ${e.message}", e)
            file?.delete()
            false
        }
    }

    /**
     * 挂起版本：请求 TTS + 等待播放完成才返回
     * 适合观战模式等需要串行播放的场景
     */
    suspend fun speakSuspend(text: String, voiceId: String = "mimo_default"): Boolean {
        if (!apiConfig.isTtsReady()) {
            Log.w("TTSPlayer", "TTS 未就绪（未配置或未测试通过），跳过语音")
            return false
        }
        if (text.isBlank()) return false
        var file: File? = null
        return try {
            stop()
            val input = if (text.length > 200) text.substring(0, 200) else text
            Log.d("TTSPlayer", "请求 TTS: voice=$voiceId, text=${input.take(30)}...")
            val audioBytes = ttsClient.synthesize(input, voiceId)
            if (audioBytes == null || audioBytes.isEmpty()) {
                Log.w("TTSPlayer", "TTS 返回空数据")
                return false
            }
            Log.d("TTSPlayer", "TTS 返回 ${audioBytes.size} 字节")
            file = File.createTempFile("tts_", ".wav")
            FileOutputStream(file).use { it.write(audioBytes) }
            tempFile = file

            suspendCancellableCoroutine { cont ->
                var resumed = false
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnPreparedListener { it.start() }
                    setOnCompletionListener {
                        release(); cleanup()
                        if (!resumed) { resumed = true; cont.resume(true) }
                    }
                    setOnErrorListener { mp, what, extra ->
                        Log.e("TTSPlayer", "MediaPlayer 错误: what=$what extra=$extra")
                        mp.release(); cleanup()
                        if (!resumed) { resumed = true; cont.resume(false) }
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
                cont.invokeOnCancellation {
                    if (!resumed) { resumed = true }
                    try { mp.release() } catch (_: Exception) {}
                    cleanup()
                }
            }
        } catch (e: Exception) {
            Log.e("TTSPlayer", "TTS 播放失败: ${e.message}", e)
            file?.delete()
            false
        }
    }

    fun speakAsync(text: String, voiceId: String = "mimo_default", onDone: ((Boolean) -> Unit)? = null) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val ok = speak(text, voiceId)
                if (!ok) Log.w("TTSPlayer", "TTS 播放失败: text=${text.take(30)}...")
                onDone?.invoke(ok)
            } catch (e: Exception) {
                Log.e("TTSPlayer", "TTS 异步播放异常: ${e.message}", e)
                onDone?.invoke(false)
            }
        }
    }

    fun stop() {
        try { mediaPlayer?.let { if (it.isPlaying) it.stop(); it.release() } } catch (_: Exception) {}
        mediaPlayer = null; cleanup()
    }

    fun isPlaying() = mediaPlayer?.isPlaying == true

    fun release() = stop()

    private fun cleanup() { tempFile?.delete(); tempFile = null }
}
