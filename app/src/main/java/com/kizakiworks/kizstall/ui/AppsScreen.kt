package com.kizakiworks.kizstall.ui

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import com.kizakiworks.kizstall.core.Selection
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.InstalledApp
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(
    apps: List<InstalledApp>,
    loading: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    /** Whether this page is the one showing; the pager keeps neighbours composed. */
    active: Boolean,
    /** Silent engines remove without asking, so the question has to be asked here. */
    confirmUninstall: Boolean,
    exportProgress: Float?,
    onExport: (InstalledApp) -> Unit,
    onUninstall: (List<InstalledApp>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(emptySet<String>()) }

    // The app being previewed, and how far down the screen its row was.
    var peek by remember { mutableStateOf<InstalledApp?>(null) }
    var peekOrigin by remember { mutableFloatStateOf(0.5f) }

    var confirming by remember { mutableStateOf<List<InstalledApp>?>(null) }
    val ownPackage = LocalContext.current.packageName
    val focus = LocalFocusManager.current

    fun stopSelecting() {
        selecting = false
        selected = emptySet()
    }
    fun remove(targets: List<InstalledApp>) {
        onUninstall(targets)
        stopSelecting()
    }
    fun askToRemove(targets: List<InstalledApp>) {
        if (confirmUninstall) confirming = targets else remove(targets)
    }

    // Back steps out one layer at a time: the keyboard (Android handles that one itself),
    // then multi-select, then the search words, and only then the page. Later handlers win.
    BackHandler(enabled = active && query.isNotEmpty()) {
        query = ""
        focus.clearFocus()
    }
    BackHandler(enabled = active && selecting) { stopSelecting() }

    LaunchedEffect(active) { if (!active) focus.clearFocus() }
    // A refresh can find that a ticked app has since gone.
    LaunchedEffect(apps) {
        if (apps.isNotEmpty()) selected = selected intersect apps.mapTo(HashSet()) { it.packageName }
    }

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else {
            val q = query.lowercase(Locale.getDefault())
            apps.filter {
                it.label.lowercase(Locale.getDefault()).contains(q) ||
                    it.packageName.contains(q, ignoreCase = true)
            }
        }
    }

    Scaffold(
        topBar = {
            ScreenHeader(
                title = if (selecting) stringResource(R.string.apps_selected, selected.size)
                else stringResource(R.string.apps_title),
                onBack = if (selecting) ({ stopSelecting() }) else null,
                backIcon = Icons.Outlined.Close,
                centerTitle = !selecting,
            ) {
                if (!selecting) {
                    RoundIconButton(Icons.Outlined.Checklist, stringResource(R.string.apps_select)) {
                        selecting = true
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val visible = filtered.mapTo(HashSet()) { it.packageName }
                        HeaderChip(stringResource(R.string.apps_select_all)) {
                            selected = Selection.all(selected, visible, ownPackage)
                        }
                        HeaderChip(stringResource(R.string.apps_select_invert)) {
                            selected = Selection.invert(selected, visible, ownPackage)
                        }
                        if (selected.isNotEmpty()) {
                            RoundIconButton(Icons.Outlined.Delete, stringResource(R.string.apps_uninstall_selected)) {
                                askToRemove(apps.filter { it.packageName in selected })
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (exportProgress != null) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        stringResource(R.string.exporting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    StripedProgress(exportProgress)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.apps_search)) },
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            )

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                else -> {
                    val pull = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = onRefresh,
                        state = pull,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pull,
                                isRefreshing = refreshing,
                                modifier = Modifier.align(Alignment.TopCenter),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                    ) {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            // Inside the list, so an empty result can still be pulled to refresh.
                            if (filtered.isEmpty()) item {
                                Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        stringResource(R.string.apps_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            items(filtered, key = { it.packageName }) { app ->
                                AppRow(
                                    app = app,
                                    selecting = selecting,
                                    checked = app.packageName in selected,
                                    onToggleSelect = {
                                        selected =
                                            if (app.packageName in selected) selected - app.packageName
                                            else selected + app.packageName
                                    },
                                    onPeek = { origin ->
                                        peekOrigin = origin
                                        peek = app
                                    },
                                    onExport = onExport,
                                    onUninstall = { askToRemove(listOf(app)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    peek?.let { app ->
        AppPeek(
            app = app,
            originY = peekOrigin,
            onExport = { onExport(app) },
            onUninstall = { askToRemove(listOf(app)) },
            onDismiss = { peek = null },
        )
    }

    confirming?.let { targets ->
        UninstallConfirm(
            targets = targets,
            includesSelf = targets.any { it.packageName == ownPackage },
            onConfirm = {
                confirming = null
                remove(targets)
            },
            onDismiss = { confirming = null },
        )
    }
}

/** A short worded action in the header. */
@Composable
private fun HeaderChip(text: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = source,
        modifier = Modifier.height(44.dp).pressScale(source),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun UninstallConfirm(
    targets: List<InstalledApp>,
    includesSelf: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = scheme.surfaceContainerHigh,
        title = {
            Text(
                if (targets.size == 1) stringResource(R.string.uninstall_confirm_one, targets.first().label)
                else stringResource(R.string.uninstall_confirm_many, targets.size),
                fontSize = 19.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Every name is listed: ticks hidden by a search are part of the removal too.
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    targets.forEach { app ->
                        Text(
                            if (targets.size == 1) app.packageName else app.label,
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(stringResource(R.string.uninstall_confirm_warning), fontSize = 13.sp, lineHeight = 19.sp)
                if (includesSelf) {
                    Text(
                        stringResource(R.string.uninstall_confirm_self),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = scheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.apps_uninstall), color = scheme.error, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            // Neutral, so the removing button is the only coloured one: in the coral
            // theme the accent and the error colour are close enough to be mistaken.
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.onSurfaceVariant),
            ) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: InstalledApp,
    selecting: Boolean,
    checked: Boolean,
    onToggleSelect: () -> Unit,
    onPeek: (originY: Float) -> Unit,
    onExport: (InstalledApp) -> Unit,
    onUninstall: () -> Unit,
) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val screen = LocalView.current
    var menu by remember { mutableStateOf(false) }
    var centerY by remember { mutableFloatStateOf(0f) }

    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.onGloballyPositioned { centerY = it.boundsInWindow().center.y },
        shape = RoundedCornerShape(16.dp),
        color = if (checked) scheme.primary.copy(alpha = 0.12f) else scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (checked) scheme.primary.copy(alpha = 0.4f) else Color.Transparent),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                // A tap acts on the row; holding it previews the app, in either mode.
                .combinedClickable(
                    onClick = { if (selecting) onToggleSelect() else menu = true },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPeek(centerY / screen.height.coerceAtLeast(1))
                    },
                )
                // Without the overflow button the text needs its own breathing room.
                .padding(start = 10.dp, end = if (selecting) 14.dp else 2.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                SelectionDot(checked)
                Spacer(Modifier.width(10.dp))
            }
            AppIcon(app.packageName, app.label)
            Spacer(Modifier.width(10.dp))
            // Two lines: name and size, then the package name on a line of its own.
            // Everything else is in the long-press preview.
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            app.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (app.splitCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Surface(shape = CircleShape, color = scheme.surfaceContainerHighest) {
                                Text(
                                    stringResource(R.string.apps_splits, app.splitCount),
                                    Modifier.padding(horizontal = 6.dp),
                                    fontSize = 10.sp,
                                    lineHeight = 16.sp,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        Formatter.formatShortFileSize(ctx, app.totalSize),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Text(
                    app.packageName,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = scheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!selecting) {
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.apps_actions),
                        )
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.apps_export)) },
                            leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
                            onClick = { menu = false; onExport(app) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.apps_uninstall)) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                            onClick = { menu = false; onUninstall() },
                        )
                    }
                }
            }
        }
    }
}

/** A compact tick circle; the stock checkbox reserves twice the width. */
@Composable
private fun SelectionDot(checked: Boolean) {
    val scheme = MaterialTheme.colorScheme
    if (checked) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = scheme.onPrimary)
        }
    } else {
        Box(Modifier.size(22.dp).border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape))
    }
}

/** The app's real launcher icon, loaded off the main thread; an initial stands in until then. */
@Composable
internal fun AppIcon(packageName: String, label: String, size: Dp = 36.dp) {
    val ctx = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ctx.packageManager.getApplicationIcon(packageName).toBitmap(168, 168).asImageBitmap()
            }.getOrNull()
        }
    }
    val radius = size * 0.31f
    Box(Modifier.size(size).clip(RoundedCornerShape(radius))) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
            ?: InitialTile(label, size = size, radius = radius)
    }
}
