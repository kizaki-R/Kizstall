package com.kizakiworks.kizstall.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat

/**
 * Receives PackageInstaller session results. STATUS_PENDING_USER_ACTION
 * carries the system confirmation dialog as an extra Intent that we must
 * launch ourselves; everything else is a terminal result.
 */
class InstallResultReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION = "com.kizakiworks.kizstall.INSTALL_RESULT"
        const val EXTRA_REQUEST = "request"
        const val EXTRA_SESSION = "session"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val request = intent.getLongExtra(EXTRA_REQUEST, InstallEvents.NO_REQUEST)
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (request == InstallEvents.NO_REQUEST) {
                    // An uninstall: nothing waits on it, so open its dialog from here.
                    if (confirm != null) {
                        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(confirm) }
                    }
                } else {
                    // The screen that asked opens it, into its own task, so that leaving
                    // and coming back finds the dialog still on top.
                    val session = intent.getIntExtra(EXTRA_SESSION, -1)
                    InstallEvents.post(InstallEvent.AwaitingUserAction(request, session, confirm))
                }
            }
            else -> InstallEvents.post(
                InstallEvent.Finished(
                    request = request,
                    status = status,
                    packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME),
                    rawMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
                )
            )
        }
    }
}
