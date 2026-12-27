package com.werewolf.app.service

import android.content.Context

object MotionPrefs {
    private const val PREFS_NAME = "motion_preferences"
    private const val REDUCE_MOTION = "reduce_motion"
    private const val LOW_PERFORMANCE = "low_performance"

    fun reduceMotion(context: Context): Boolean = preferences(context).getBoolean(REDUCE_MOTION, false)
    fun lowPerformance(context: Context): Boolean = preferences(context).getBoolean(LOW_PERFORMANCE, false)

    fun setReduceMotion(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(REDUCE_MOTION, enabled).apply()
    }

    fun setLowPerformance(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(LOW_PERFORMANCE, enabled).apply()
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
