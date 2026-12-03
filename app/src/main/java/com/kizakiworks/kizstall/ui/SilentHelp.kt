package com.kizakiworks.kizstall.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.Vendor
import com.kizakiworks.kizstall.install.InstallEngine

/** What to check when a Shizuku or Root install still brings up a system screen. */
@Composable
fun SilentHelpDialog(engine: InstallEngine, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // This phone's own maker first; the rest of the list would only be noise.
    val steps = buildList {
        add(
            when (Vendor.of(Build.MANUFACTURER)) {
                Vendor.HONOR_HUAWEI -> R.string.silent_help_honor
                Vendor.XIAOMI -> R.string.silent_help_xiaomi
                Vendor.OPPO -> R.string.silent_help_oppo
                Vendor.OTHER -> R.string.silent_help_other
            }
        )
        if (engine == InstallEngine.SHIZUKU) add(R.string.silent_help_shizuku)
        if (engine == InstallEngine.ROOT) add(R.string.silent_help_root)
        add(R.string.silent_help_protect)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = scheme.surfaceContainerHigh,
        title = {
            Text(
                stringResource(R.string.silent_help_title),
                fontSize = 19.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.silent_help_intro), fontSize = 14.sp, lineHeight = 21.sp)
                steps.forEachIndexed { index, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${index + 1}.", fontSize = 14.sp, lineHeight = 21.sp, color = scheme.primary)
                        Text(stringResource(step), fontSize = 14.sp, lineHeight = 21.sp, color = scheme.onSurface)
                    }
                }
                Text(
                    stringResource(R.string.silent_help_warning),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = scheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); ctx.openDeveloperOptions() }) {
                Text(stringResource(R.string.silent_help_open), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.silent_help_close)) }
        },
    )
}

/** Developer options, or the settings app where that screen is hidden. */
private fun Context.openDeveloperOptions() {
    listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Settings.ACTION_SETTINGS).any { action ->
        runCatching { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
