package com.kizakiworks.kizstall.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.AppDetails
import com.kizakiworks.kizstall.core.ArchSpec
import com.kizakiworks.kizstall.core.ArchiveFormat
import com.kizakiworks.kizstall.core.InstalledApp
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Long-press preview of an installed app: the card grows out of the pressed row over a
 * dimmed (and, from Android 12, blurred) list, and tapping outside puts it back.
 *
 * [originY] is where the pressed row sits, as a fraction of the screen height.
 */
@Composable
fun AppPeek(
    app: InstalledApp,
    originY: Float,
    onExport: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f)) }

    /** Plays the card back before the dialog goes away, then does what was asked. */
    fun close(then: () -> Unit = {}) {
        scope.launch {
            shown.animateTo(0f, tween(140))
            onDismiss()
            then()
        }
    }

    val details by produceState<AppDetails?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) { AppDetails.load(ctx, app) }
    }

    Dialog(
        onDismissRequest = { close() },
        // The dialog covers the whole screen and keeps clear of the system bars itself.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window ?: return@LaunchedEffect
            // Left alone, the dialog is placed inside the system bars yet sized to the whole
            // screen, so in landscape it ran off the right and the bottom.
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= 30) {
                window.attributes = window.attributes.apply {
                    fitInsetsTypes = 0
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            }
            window.setDimAmount(0.62f)
            if (Build.VERSION.SDK_INT >= 31) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = 40 }
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                // Before the insets, so a tap anywhere outside the cards closes.
                .clickable(remember { MutableInteractionSource() }, indication = null) { close() }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(contentAlignment = Alignment.Center) {
                // Stacked, the four actions would leave a short screen no room for the details.
                val sideBySide = maxHeight < 480.dp && maxWidth > maxHeight
                val card = Modifier
                    .graphicsLayer {
                        val t = shown.value
                        scaleX = 0.7f + 0.3f * t
                        scaleY = 0.7f + 0.3f * t
                        alpha = t.coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.5f, originY.coerceIn(0f, 1f))
                    }
                    // Taps on the card itself must not reach the dismissing backdrop.
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                val info: @Composable (Modifier) -> Unit = { modifier ->
                    Surface(
                        modifier,
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        PeekDetails(ctx, app, details)
                    }
                }
                val actions: @Composable (Modifier) -> Unit = { modifier ->
                    Surface(
                        modifier,
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            PeekAction(Icons.AutoMirrored.Outlined.OpenInNew, R.string.open_app) {
                                close { ctx.openApp(app.packageName) }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                            PeekAction(Icons.Outlined.Archive, R.string.apps_export) { close(onExport) }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                            PeekAction(Icons.Outlined.Info, R.string.apps_system_info) {
                                close { ctx.openSystemInfo(app.packageName) }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                            PeekAction(Icons.Outlined.Delete, R.string.apps_uninstall, destructive = true) {
                                close(onUninstall)
                            }
                        }
                    }
                }
                if (sideBySide) {
                    Row(
                        Modifier.widthIn(max = 760.dp).then(card),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        info(Modifier.weight(1f))
                        actions(Modifier.width(260.dp))
                    }
                } else {
                    Column(
                        Modifier.widthIn(max = 460.dp).then(card),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        info(Modifier.weight(1f, fill = false).fillMaxWidth())
                        actions(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun PeekDetails(ctx: Context, app: InstalledApp, details: AppDetails?) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AppIcon(app.packageName, app.label, size = 56.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    app.label,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Selectable, so the package name can be copied.
                SelectionContainer {
                    Text(
                        app.packageName,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        PeekRow(R.string.detail_version, "${app.versionName ?: "—"} (${app.versionCode})")
        PeekRow(R.string.peek_apk_size, Formatter.formatShortFileSize(ctx, app.totalSize))
        if (details != null) {
            PeekRow(R.string.spec_arch, archText(ArchiveFormat.APK, ArchSpec(details.abis)))
            PeekRow(
                R.string.detail_sdk,
                if (details.minSdk != null) {
                    stringResource(R.string.detail_sdk_value, details.minSdk, details.targetSdk)
                } else details.targetSdk.toString(),
            )
            PeekRow(R.string.peek_permissions, details.permissionCount.toString())
            PeekRow(R.string.peek_installer, details.installer ?: stringResource(R.string.peek_unknown))
            PeekRow(R.string.peek_installed, formatTime(ctx, details.firstInstalled))
            PeekRow(R.string.peek_updated, formatTime(ctx, details.lastUpdated))
            PeekRow(
                R.string.peek_splits,
                if (details.splitNames.isEmpty()) stringResource(R.string.detail_none)
                else details.splitNames.joinToString("\n"),
            )
            SelectionContainer {
                Text(
                    details.apkPath,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = scheme.outline,
                )
            }
        }
    }
}

@Composable
private fun PeekRow(labelRes: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(labelRes),
            Modifier.alignByBaseline(),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            Modifier.weight(1f).alignByBaseline(),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun PeekAction(icon: ImageVector, labelRes: Int, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(labelRes), Modifier.weight(1f), fontSize = 15.sp, color = color)
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = color)
    }
}

private fun formatTime(ctx: Context, millis: Long): String {
    val date = Date(millis)
    return DateFormat.getMediumDateFormat(ctx).format(date) + " " + DateFormat.getTimeFormat(ctx).format(date)
}

// NEW_TASK because below Android 13 the composition's context is not the activity itself.
private fun Context.openApp(pkg: String) {
    packageManager.getLaunchIntentForPackage(pkg)
        ?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

private fun Context.openSystemInfo(pkg: String) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}
