package com.werewolf.app.service

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import com.werewolf.ai.ApiConfig
import com.werewolf.ai.TTSClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * TTS 语音播放服务（串行播放 + 提前合成预取）
 * - 所有语音请求按到达顺序依次播放，前一条没播完不会开始下一条
 * - 长文本按句子切成多段、整条文字都会被读出来（不再截断）
 * - 支持 prefetch：在文字还没轮到显示前先合成音频，轮到播放时直接播，减少等待
 * - 支持倍速播放（只影响语音播放速度）与跳过当前整条语音
 */
@Singleton
class TTSPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ttsClient: TTSClient,
    private val apiConfig: ApiConfig
) {
    private data class SpeakTask(
        val text: String,
        val voiceId: String,
        val onDone: ((Boolean) -> Unit)? = null,
        val deferred: CompletableDeferred<Boolean>? = null
    )

    private data class PreparedTask(
        val task: SpeakTask,
        val chunks: List<ByteArray>
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 已合成待播放队列（容量 2） */
    private val preparedQueue = Channel<PreparedTask>(capacity = 2)

    private var playJob: Job? = null

    @Volatile
    private var volume: Float = AudioPrefs.voiceVolume(context)

    @Volatile
    private var playbackSpeed: Float = 1.0f

    /** 跳过当前整条语音 */
    @Volatile
    private var skipRequested: Boolean = false

    /** 播放线程当前是否正在处理某条语音（用于忽略无效的 skip） */
    @Volatile
    private var taskActive: Boolean = false

    /** 某条语音正在等待合成/进入播放队列（此时也允许跳过） */
    @Volatile
    private var awaitingStart: Boolean = false

    @Volatile
    private var currentMp: MediaPlayer? = null

    @Volatile
    private var currentCancel: (() -> Unit)? = null

    /** 预取缓存：key -> 合成中的音频分段（最多同时合成 2 条语音） */
    private val prefetchSemaphore = Semaphore(2)
    private val prefetched = ConcurrentHashMap<String, Deferred<List<ByteArray>?>>()

    private val cacheDir: File by lazy {
        val dir = File(context.cacheDir, "werewolf_tts")
        if (!dir.exists()) dir.mkdirs()
        dir
    }

    init {
        playJob = scope.launch {
            for (prepared in preparedQueue) {
                taskActive = true
                awaitingStart = false
                var ok = true
                Log.d("TTSPlayer", "开始播放: voice=${prepared.task.voiceId}, chunks=${prepared.chunks.size}")
                try {
                    for ((idx, bytes) in prepared.chunks.withIndex()) {
                        if (skipRequested) {
                            skipRequested = false
                            ok = false
                            Log.d("TTSPlayer", "跳过任务(播放前) chunk=${idx + 1}/${prepared.chunks.size}")
                            break
                        }
                        val chunkOk = playAudioBytes(bytes, idx + 1, prepared.chunks.size)
                        if (!chunkOk) {
                            ok = false
                            if (skipRequested) {
                                skipRequested = false
                                Log.d("TTSPlayer", "语音被跳过")
                            }
                            break
                        }
                    }
                } catch (e: Exception) {
                    ok = false
                    Log.e("TTSPlayer", "播放异常: ${e.message}", e)
                } finally {
                    skipRequested = false
                    taskActive = false
                    Log.d("TTSPlayer", "任务结束: ok=$ok")
                    prepared.task.deferred?.complete(ok)
                    prepared.task.onDone?.invoke(ok)
                }
            }
        }
    }

    private fun keyOf(text: String, voiceId: String): String = "$voiceId|${text.hashCode()}|${text.length}"

    /** 提前合成一条语音（不播放）；同一条语音重复调用只合成一次 */
    fun prefetch(text: String, voiceId: String) {
        if (!apiConfig.isTtsReady() || text.isBlank()) return
        val key = keyOf(text, voiceId)
        if (prefetched.containsKey(key)) return
        val job = scope.async(Dispatchers.IO) {
            prefetchSemaphore.withPermit { synthesizeChunks(text, voiceId) }
        }
        prefetched[key] = job
    }

    private suspend fun synthesizeChunks(text: String, voiceId: String): List<ByteArray>? {
        if (!apiConfig.isTtsReady()) {
            Log.w("TTSPlayer", "TTS 未就绪（未配置），跳过语音")
            return null
        }
        if (text.isBlank()) return null
        return try {
            val pieces = splitIntoChunks(text)
            Log.d("TTSPlayer", "合成语音: voice=$voiceId, len=${text.length}, 分段=${pieces.size}")
            val audios = coroutineScope {
                pieces.map { chunk ->
                    async(Dispatchers.IO) { ttsClient.synthesize(chunk, voiceId) }
                }.awaitAll()
            }
            if (audios.any { it == null || it.isEmpty() }) {
                Log.w("TTSPlayer", "TTS 返回空数据")
                null
            } else {
                Log.d("TTSPlayer", "合成完成: chunks=${audios.size}, sizes=${audios.map { it?.size }}")
                audios.filterNotNull()
            }
        } catch (e: Exception) {
            Log.e("TTSPlayer", "TTS 合成失败: ${e.message}", e)
            null
        }
    }

    /** 把长文本按句子切成不超过 maxLen 的分段，保证整段文字都会被读出来 */
    private fun splitIntoChunks(text: String, maxLen: Int = 180): List<String> {
        val clean = text.trim()
        if (clean.length <= maxLen) return listOf(clean)
        val sentences = clean.split(Regex("(?<=[。！？!?；;\\n])")).map { it.trim() }.filter { it.isNotEmpty() }
        val chunks = mutableListOf<String>()
        val sb = StringBuilder()
        for (sentence in sentences) {
            if (sentence.length > maxLen) {
                if (sb.isNotEmpty()) {
                    chunks.add(sb.toString())
                    sb.clear()
                }
                var i = 0
                while (i < sentence.length) {
                    val end = minOf(i + maxLen, sentence.length)
                    chunks.add(sentence.substring(i, end))
                    i = end
                }
            } else if (sb.length + sentence.length > maxLen) {
                chunks.add(sb.toString())
                sb.clear()
                sb.append(sentence)
            } else {
                sb.append(sentence)
            }
        }
        if (sb.isNotEmpty()) chunks.add(sb.toString())
        return chunks.ifEmpty { listOf(clean) }
    }

    /** 播放一段音频字节，播完才返回 true */
    private suspend fun playAudioBytes(audioBytes: ByteArray, chunkIdx: Int = 1, chunkTotal: Int = 1): Boolean {
        var file: File? = null
        return try {
            file = File.createTempFile("tts_", ".wav", cacheDir)
            FileOutputStream(file).use { it.write(audioBytes) }
            val tmpFile = file
            suspendCancellableCoroutine { cont ->
                var resumed = false
                val mp = MediaPlayer()
                fun finish(ok: Boolean) {
                    if (!resumed) {
                        resumed = true
                        cont.resume(ok)
                    }
                }
                try {
                    mp.setDataSource(tmpFile.absolutePath)
                    mp.setVolume(volume, volume)
                    mp.setOnPreparedListener { player ->
                        Log.d("TTSPlayer", "onPrepared chunk=$chunkIdx/$chunkTotal, speed=$playbackSpeed")
                        try {
                            val params = PlaybackParams()
                            player.playbackParams = params.setSpeed(playbackSpeed).setPitch(1.0f)
                        } catch (e: Exception) {
                            Log.w("TTSPlayer", "设置倍速失败: ${e.message}")
                        }
                        player.start()
                    }
                    mp.setOnCompletionListener {
                        Log.d("TTSPlayer", "onCompletion chunk=$chunkIdx/$chunkTotal")
                        try { it.release() } catch (_: Exception) {}
                        if (currentMp === it) currentMp = null
                        currentCancel = null
                        tmpFile.delete()
                        finish(true)
                    }
                    mp.setOnErrorListener { player, what, extra ->
                        Log.e("TTSPlayer", "MediaPlayer 错误: what=$what extra=$extra")
                        try { player.release() } catch (_: Exception) {}
                        if (currentMp === player) currentMp = null
                        currentCancel = null
                        tmpFile.delete()
                        finish(false)
                        true
                    }
                    mp.prepareAsync()
                    currentMp = mp
                    currentCancel = {
                        try { mp.release() } catch (_: Exception) {}
                        if (currentMp === mp) currentMp = null
                        tmpFile.delete()
                        finish(false)
                    }
                } catch (e: Exception) {
                    Log.e("TTSPlayer", "播放初始化失败: ${e.message}", e)
                    try { mp.release() } catch (_: Exception) {}
                    tmpFile.delete()
                    finish(false)
                }
                cont.invokeOnCancellation {
                    try { mp.release() } catch (_: Exception) {}
                    if (currentMp === mp) currentMp = null
                    tmpFile.delete()
                    if (!resumed) resumed = true
                }
            }
        } catch (e: Exception) {
            Log.e("TTSPlayer", "TTS 播放失败: ${e.message}", e)
            file?.delete()
            false
        }
    }

    /** 调节玩家语音音量（0f..1f），立即作用于正在播放的语音 */
    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        try {
            currentMp?.setVolume(volume, volume)
        } catch (_: Exception) {}
    }

    fun getVolume(): Float = volume

    /** 语音播放倍速（0.5x..4x），立即作用于正在播放的语音 */
    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 4f)
        try {
            currentMp?.let { mp ->
                val params = PlaybackParams()
                mp.playbackParams = params.setSpeed(playbackSpeed).setPitch(1.0f)
            }
        } catch (_: Exception) {}
    }

    fun getPlaybackSpeed(): Float = playbackSpeed

    /** 跳过当前正在播放/等待合成中的整条语音，队列继续播下一条 */
    fun skipCurrent() {
        if (!taskActive && !awaitingStart) return
        skipRequested = true
        if (taskActive) {
            try {
                currentCancel?.invoke()
            } catch (_: Exception) {}
        }
    }

    /** 同步播放（阻塞直到播完），已很少使用 */
    fun speak(text: String, voiceId: String = "mimo_default"): Boolean =
        runBlocking { speakSuspend(text, voiceId) }

    /** 挂起版本：优先使用预取好的音频，否则现场合成；等待本条语音播放完成才返回 */
    suspend fun speakSuspend(text: String, voiceId: String = "mimo_default"): Boolean {
        if (!apiConfig.isTtsReady() || text.isBlank()) return false
        awaitingStart = true
        try {
            val key = keyOf(text, voiceId)
            val pendingPrefetch = prefetched.remove(key)
            val chunks: List<ByteArray>? = try {
                pendingPrefetch?.await() ?: synthesizeChunks(text, voiceId)
            } catch (e: Exception) {
                Log.e("TTSPlayer", "预取音频失败，重新合成: ${e.message}")
                synthesizeChunks(text, voiceId)
            }
            if (chunks.isNullOrEmpty()) {
                skipRequested = false
                return false
            }
            val deferred = CompletableDeferred<Boolean>()
            preparedQueue.send(PreparedTask(SpeakTask(text, voiceId, null, deferred), chunks))
            return deferred.await()
        } finally {
            awaitingStart = false
        }
    }

    /** 异步排队播放：立即返回，按调用顺序依次合成并播放 */
    fun speakAsync(text: String, voiceId: String = "mimo_default", onDone: ((Boolean) -> Unit)? = null) {
        if (!apiConfig.isTtsReady() || text.isBlank()) {
            onDone?.invoke(false)
            return
        }
        scope.launch {
            val ok = try { speakSuspend(text, voiceId) } catch (_: Exception) { false }
            onDone?.invoke(ok)
        }
    }

    /** 停止当前语音（不清空队列） */
    fun stop() {
        try {
            currentCancel?.invoke()
        } catch (_: Exception) {}
        currentCancel = null
        try { currentMp?.release() } catch (_: Exception) {}
        currentMp = null
    }

    /** 停止当前语音并清空排队/预取中的语音（新开一局 / 游戏结束时调用） */
    fun stopAll() {
        for ((key, job) in prefetched) {
            try { job.cancel() } catch (_: Exception) {}
            prefetched.remove(key)
        }
        prefetched.clear()
        while (true) {
            val prepared = preparedQueue.tryReceive().getOrNull() ?: break
            prepared.task.deferred?.complete(false)
            prepared.task.onDone?.invoke(false)
        }
        skipRequested = false
        stop()
    }

    fun isPlaying() = try { currentMp?.isPlaying == true } catch (_: Exception) { false }

    /** 完全释放资源：停止播放 + 清理临时文件 + 清空缓存目录 */
    fun release() {
        stopAll()
        try {
            cacheDir.listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {}
    }
}
