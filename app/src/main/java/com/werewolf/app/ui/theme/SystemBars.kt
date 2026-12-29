package com.werewolf.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun SetStatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    var ctx: Context? = view.context
    var activity: Activity? = null
    while (ctx != null) {
        if (ctx is Activity) {
            activity = ctx
            break
        }
        ctx = (ctx as? ContextWrapper)?.baseContext
    }
    val resolvedActivity = activity ?: return
    SideEffect {
        WindowCompat.getInsetsController(resolvedActivity.window, view)
            .isAppearanceLightStatusBars = darkIcons
    }
}
