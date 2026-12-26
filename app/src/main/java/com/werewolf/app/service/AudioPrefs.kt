package com.werewolf.app.service

import android.content.Context

/**
 * 音频音量偏好的本地存储（BGM 音量 / 玩家语音音量，取值 0f..1f）
 */
object AudioPrefs {
    private const val PREFS = "audio_prefs"
    private const val KEY_BGM = "bgm_volume"
    private const val KEY_VOICE = "voice_volume"

    const val DEFAULT_BGM = 0.22f
    const val DEFAULT_VOICE = 0.8f

    fun bgmVolume(context: Context): Float =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getFloat(KEY_BGM, DEFAULT_BGM).coerceIn(0f, 1f)

    fun voiceVolume(context: Context): Float =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getFloat(KEY_VOICE, DEFAULT_VOICE).coerceIn(0f, 1f)

    fun setBgmVolume(context: Context, v: Float) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_BGM, v.coerceIn(0f, 1f)).apply()
    }

    fun setVoiceVolume(context: Context, v: Float) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_VOICE, v.coerceIn(0f, 1f)).apply()
    }
}
