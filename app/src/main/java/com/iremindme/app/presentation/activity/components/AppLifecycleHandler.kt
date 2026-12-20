package com.iremindme.app.presentation.activity.components

import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.iremindme.app.common.pref.AppPreferences

@Composable
fun AppLifecycleHandler(
    prefs: AppPreferences,
    window: Window?,
) {
    LaunchedEffect(prefs.secureScreenEnabled) {
        window?.let {
            if (prefs.secureScreenEnabled) {
                it.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                it.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    LaunchedEffect(prefs.keepScreenOn) {
        window?.let {
            if (prefs.keepScreenOn) {
                it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
}