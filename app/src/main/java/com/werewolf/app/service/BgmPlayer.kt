package com.werewolf.app.service

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.werewolf.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 背景音乐播放器：白天/黑夜两首 8-bit BGM 循环播放，按阶段切换
 */
@Singleton
class BgmPlayer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var player: MediaPlayer? = null
    private var currentNight: Boolean? = null
    @Volatile private var volume: Float = AudioPrefs.bgmVolume(context)

    /** 按阶段切换 BGM（白天 = bgm_day，黑夜 = bgm_night）；同一首不重复重启 */
    fun setNight(night: Boolean) {
        if (currentNight == night && player != null) {
            try {
                if (!player!!.isPlaying && volume > 0f) player!!.start()
            } catch (_: Exception) {}
            return
        }
        releasePlayer()
        val resId = if (night) R.raw.bgm_night else R.raw.bgm_day
        try {
            player = MediaPlayer.create(context, resId)?.apply {
                isLooping = true
                setVolume(volume, volume)
                if (volume > 0f) start()
            }
            currentNight = night
        } catch (e: Exception) {
            Log.e("BgmPlayer", "播放 BGM 失败: ${e.message}", e)
            currentNight = null
        }
    }

    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        try {
            player?.setVolume(volume, volume)
        } catch (_: Exception) {}
    }

    fun stop() {
        releasePlayer()
        currentNight = null
    }

    fun isPlaying(): Boolean = try { player?.isPlaying == true } catch (_: Exception) { false }

    private fun releasePlayer() {
        try {
            if (player?.isPlaying == true) player?.stop()
            player?.release()
        } catch (_: Exception) {}
        player = null
    }
}
