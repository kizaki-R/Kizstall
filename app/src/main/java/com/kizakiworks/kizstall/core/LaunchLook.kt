package com.kizakiworks.kizstall.core

import android.app.Activity
import android.os.Build
import com.kizakiworks.kizstall.R

/**
 * What shows before and behind the first frame: the window, and from Android 12 the system's
 * launch screen, both in the chosen theme colour.
 */
object LaunchLook {

    fun theme(accent: Accent): Int = when (accent) {
        Accent.TEAL -> R.style.Theme_ApksInstaller_Teal
        Accent.COBALT -> R.style.Theme_ApksInstaller_Cobalt
        Accent.VIOLET -> R.style.Theme_ApksInstaller_Violet
        Accent.CORAL -> R.style.Theme_ApksInstaller_Coral
    }

    /** For this window now, and for the launch screen of every start from here on. */
    fun apply(activity: Activity, accent: Accent) {
        activity.setTheme(theme(accent))
        activity.window.setBackgroundDrawableResource(
            when (accent) {
                Accent.TEAL -> R.color.window_teal
                Accent.COBALT -> R.color.window_cobalt
                Accent.VIOLET -> R.color.window_violet
                Accent.CORAL -> R.color.window_coral
            }
        )
        // The system remembers this, which is the only way to colour a screen it draws
        // before any of our code runs.
        if (Build.VERSION.SDK_INT >= 31) activity.splashScreen.setSplashScreenTheme(theme(accent))
    }
}
