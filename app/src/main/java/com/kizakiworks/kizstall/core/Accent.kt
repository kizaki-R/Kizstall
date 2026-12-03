package com.kizakiworks.kizstall.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The four theme colours. Each one owns a launcher `<activity-alias>` in the
 * manifest with its own adaptive icon, so choosing a colour in the app also
 * changes the icon on the home screen.
 */
enum class Accent(val launcherAlias: String) {
    TEAL("com.kizakiworks.kizstall.LauncherTeal"),
    COBALT("com.kizakiworks.kizstall.LauncherCobalt"),
    VIOLET("com.kizakiworks.kizstall.LauncherViolet"),
    CORAL("com.kizakiworks.kizstall.LauncherCoral");

    companion object {
        /** Also the alias the manifest ships enabled, so a fresh install has an icon. */
        val DEFAULT = TEAL

        fun fromName(name: String?): Accent =
            values().firstOrNull { it.name == name } ?: DEFAULT
    }
}

object LauncherIcon {

    /**
     * Which alias flips to what, given the ones currently enabled. The target
     * comes first so the app never has zero launcher entries, even for an
     * instant; a launcher that sees none can drop the icon outright.
     */
    internal fun changes(enabled: Set<Accent>, target: Accent): List<Pair<Accent, Boolean>> {
        val out = mutableListOf<Pair<Accent, Boolean>>()
        if (target !in enabled) out += target to true
        Accent.values().filter { it != target && it in enabled }.forEach { out += it to false }
        return out
    }

    /**
     * Switches the home-screen icon. Call it when the app has left the
     * foreground: a launcher may restart or briefly hide the icon while it
     * re-reads the alias, and some ROMs close the task whose alias was just
     * disabled.
     */
    fun apply(context: Context, target: Accent) {
        val pm = context.packageManager
        val enabled = Accent.values().filter { isEnabled(pm, context, it) }.toSet()
        changes(enabled, target).forEach { (accent, on) ->
            pm.setComponentEnabledSetting(
                ComponentName(context, accent.launcherAlias),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    private fun isEnabled(pm: PackageManager, context: Context, accent: Accent): Boolean =
        when (pm.getComponentEnabledSetting(ComponentName(context, accent.launcherAlias))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            // DEFAULT means "whatever the manifest says".
            else -> accent == Accent.DEFAULT
        }
}
