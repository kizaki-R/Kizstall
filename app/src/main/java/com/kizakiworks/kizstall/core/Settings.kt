package com.kizakiworks.kizstall.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.kizakiworks.kizstall.install.InstallEngine
import com.kizakiworks.kizstall.install.InstallOptions

class Settings(private val context: Context) {

    private val prefs = context.getSharedPreferences("kizstall", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING, value).apply()

    var engine: InstallEngine
        get() = runCatching { InstallEngine.valueOf(prefs.getString(KEY_ENGINE, null)!!) }
            .getOrDefault(InstallEngine.ROOTLESS)
        set(value) = prefs.edit().putString(KEY_ENGINE, value.name).apply()

    /** The chosen theme colour. The launcher icon is switched to match on leaving the app. */
    var accent: Accent
        get() = Accent.fromName(prefs.getString(KEY_ACCENT, null))
        set(value) = prefs.edit().putString(KEY_ACCENT, value.name).apply()

    var openAfterInstall: Boolean
        get() = prefs.getBoolean(KEY_OPEN_AFTER, false)
        set(value) = prefs.edit().putBoolean(KEY_OPEN_AFTER, value).apply()

    /**
     * Language splits the user keeps beyond what this device asks for.
     * Someone who always wants English alongside their system language
     * should only have to say so once.
     */
    var extraLanguages: Set<String>
        get() = prefs.getStringSet(KEY_EXTRA_LANGS, emptySet()).orEmpty()
        set(value) = prefs.edit().putStringSet(KEY_EXTRA_LANGS, value).apply()

    var installOptions: InstallOptions
        get() = InstallOptions(
            allowDowngrade = prefs.getBoolean(KEY_DOWNGRADE, false),
            grantAllPermissions = prefs.getBoolean(KEY_GRANT_PERMS, false),
            allowTestOnly = prefs.getBoolean(KEY_TEST_ONLY, false),
            bypassLowTargetSdk = prefs.getBoolean(KEY_BYPASS_SDK, false),
            // A source picked in an earlier version and no longer offered counts as unset.
            installerPackage = prefs.getString(KEY_INSTALLER_PKG, null)
                ?.takeIf { it == InstallOptions.PLAY_STORE },
            asSystem = prefs.getBoolean(KEY_AS_SYSTEM, false),
        )
        set(value) = prefs.edit()
            .putBoolean(KEY_DOWNGRADE, value.allowDowngrade)
            .putBoolean(KEY_GRANT_PERMS, value.grantAllPermissions)
            .putBoolean(KEY_TEST_ONLY, value.allowTestOnly)
            .putBoolean(KEY_BYPASS_SDK, value.bypassLowTargetSdk)
            .putString(KEY_INSTALLER_PKG, value.installerPackage)
            .putBoolean(KEY_AS_SYSTEM, value.asSystem)
            .apply()

    /**
     * The broad zip/octet-stream "open with" entry. Backed by the component's
     * enabled state rather than a pref, because PackageManager is what the
     * chooser actually consults.
     */
    var zipAliasEnabled: Boolean
        get() = when (context.packageManager.getComponentEnabledSetting(aliasComponent())) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> true
        }
        set(value) {
            context.packageManager.setComponentEnabledSetting(
                aliasComponent(),
                if (value) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }

    private fun aliasComponent() =
        ComponentName(context, "com.kizakiworks.kizstall.ZipOpenAlias")

    private companion object {
        const val KEY_ONBOARDING = "onboarding_done"
        const val KEY_ENGINE = "engine"
        const val KEY_ACCENT = "accent"
        const val KEY_OPEN_AFTER = "open_after_install"
        const val KEY_DOWNGRADE = "opt_downgrade"
        const val KEY_GRANT_PERMS = "opt_grant_permissions"
        const val KEY_TEST_ONLY = "opt_test_only"
        const val KEY_BYPASS_SDK = "opt_bypass_low_target_sdk"
        const val KEY_INSTALLER_PKG = "opt_installer_package"
        const val KEY_AS_SYSTEM = "opt_as_system"
        const val KEY_EXTRA_LANGS = "extra_languages"
    }
}
