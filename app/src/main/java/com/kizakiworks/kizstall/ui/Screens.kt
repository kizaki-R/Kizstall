package com.kizakiworks.kizstall.ui

import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedContent
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.TextUnit
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Image
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.SizeTransform
import com.kizakiworks.kizstall.core.PackageTitle
import com.kizakiworks.kizstall.core.PackageSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedVisibility
import com.kizakiworks.kizstall.core.ProgressPacer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import com.kizakiworks.kizstall.core.AppLanguage
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.ArchSpec
import com.kizakiworks.kizstall.core.ArchiveFormat
import com.kizakiworks.kizstall.core.ArchiveInfo
import com.kizakiworks.kizstall.core.ArchiveWarning
import com.kizakiworks.kizstall.core.IssueLevel
import com.kizakiworks.kizstall.core.Preflight
import com.kizakiworks.kizstall.core.SplitCategory
import com.kizakiworks.kizstall.core.SplitItem
import com.kizakiworks.kizstall.install.InstallEngine
import java.util.Locale

@Composable
fun AppRoot(
    state: UiState,
    onPickFile: () -> Unit,
    onToggle: (SplitItem) -> Unit,
    onInstall: () -> Unit,
    onOpenApp: (String) -> Unit,
    onClose: () -> Unit,
    onShowGuide: () -> Unit,
    language: AppLanguage?,
    onLanguageChange: (AppLanguage) -> Unit,
    onInstallQueue: () -> Unit,
    onReshowConfirm: () -> Unit,
    onCancelConfirm: () -> Unit,
    engine: InstallEngine,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        // Keyed by the kind of state: moving between Home, Ready, Installing and Done
        // cross-fades, while updates inside one kind (progress, ticking a split) just recompose.
        AnimatedContent(
            targetState = state,
            // Installing, confirming and the result are one screen that changes in place.
            contentKey = { if (it.isInstallFlow) UiState.Installing::class else it::class },
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
            label = "flow",
        ) { s ->
            when (s) {
                is UiState.Home -> HomeContent(onPickFile, onShowGuide, language, onLanguageChange)
                is UiState.Parsing -> WorkingContent(stringResource(R.string.parsing))
                is UiState.Ready -> ReadyContent(s, engine, onToggle, onInstall, onClose)
                is UiState.Queued ->
                    QueueContent(s, onInstallQueue, engine, onClose, onReshowConfirm, onCancelConfirm)
                is UiState.Installing, is UiState.Confirming, is UiState.Done ->
                    InstallContent(s, engine, onOpenApp, onClose, onReshowConfirm, onCancelConfirm)
                is UiState.Failed -> FailedContent(s.message, onPickFile, onClose)
            }
        }
    }
}

private val ScreenPadding = 24.dp

/** Content stops growing here so a landscape phone or a tablet doesn't stretch it edge to edge. */
private val MaxContentWidth = 640.dp
private val SideBySideWidth = 760.dp
private val CornerPadding = 16.dp
/** A corner button's width and the room around it. */
private val CornerGutter = 88.dp

/** Bottom inset that keeps the last row clear of the floating bar. */
private val FloatingBarClearance = 120.dp

private val Hairline = Color.White.copy(alpha = 0.06f)

@Composable
private fun HomeContent(
    onPickFile: () -> Unit,
    onShowGuide: () -> Unit,
    language: AppLanguage?,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val switch = rememberLanguageTransition(language, onLanguageChange)
    val fading = Modifier.graphicsLayer { alpha = switch.contentAlpha }
    val scheme = MaterialTheme.colorScheme
    val logoBg = LocalAccent.current.logoBackground
    val short = isShortScreen()
    val mark: @Composable (Dp) -> Unit = { size ->
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            DashedRing(Modifier.fillMaxSize())
            Surface(
                modifier = Modifier.size(size * 0.7f),
                shape = RoundedCornerShape(size * 0.23f),
                color = logoBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            ) {
                Box(contentAlignment = Alignment.Center) { LogoMark(Modifier.size(size * 0.575f)) }
            }
        }
    }
    val words: @Composable (Alignment.Horizontal, TextAlign) -> Unit = { align, textAlign ->
        Column(horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else 8.dp)) {
            Text(
                stringResource(R.string.hero_title),
                fontSize = if (short) 24.sp else 32.sp,
                lineHeight = if (short) 28.sp else 35.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = if (short) (-0.5).sp else (-1).sp,
                textAlign = textAlign,
            )
            Text(
                stringResource(R.string.home_tagline),
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = scheme.onSurfaceVariant,
                textAlign = textAlign,
            )
        }
    }
    val pick: @Composable () -> Unit = {
        PillButton(
            stringResource(R.string.pick_file),
            onClick = onPickFile,
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Outlined.Add,
            height = if (short) 48.dp else 56.dp,
        )
    }
    val guide: @Composable () -> Unit = {
        TextButton(onClick = onShowGuide, modifier = fading) {
            Text(stringResource(R.string.home_guide), color = scheme.onSurfaceVariant)
        }
    }
    val header: @Composable () -> Unit = {
    Row(
        Modifier.fillMaxWidth().height(44.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = logoBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            ) { LogoMark(Modifier.size(36.dp)) }
            Wordmark(fontSize = 30.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Beside the switch on a short screen, where the foot of the page is under the bar.
            if (short) guide()
            LanguageSwitch(switch.selected, switch.select, compact = true)
        }
    }
    }
    val hero: @Composable () -> Unit = {
        Panel(Modifier.fillMaxWidth().then(fading), radius = 32.dp) {
            if (short) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        mark(64.dp)
                        words(Alignment.Start, TextAlign.Start)
                    }
                    pick()
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    mark(132.dp)
                    words(Alignment.CenterHorizontally, TextAlign.Center)
                    pick()
                }
            }
        }
    }
    val rowSpacing = if (short) 8.dp else 14.dp
    val features: @Composable () -> Unit = {
    Panel(Modifier.fillMaxWidth().then(fading)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            FeatureRow(Icons.Outlined.Fingerprint, R.string.feat_content, rowSpacing)
            HorizontalDivider(color = Hairline)
            FeatureRow(Icons.Outlined.Tune, R.string.feat_auto, rowSpacing)
            HorizontalDivider(color = Hairline)
            FeatureRow(Icons.Outlined.WifiOff, R.string.feat_offline, rowSpacing)
        }
    }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = if (short) SideBySideWidth else MaxContentWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = ScreenPadding, end = ScreenPadding, top = 12.dp, bottom = FloatingBarClearance),
            verticalArrangement = Arrangement.spacedBy(if (short) 10.dp else 16.dp),
        ) {
            header()
            if (short) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { hero() }
                    Box(Modifier.weight(1f)) { features() }
                }
            } else {
                hero()
                features()
                Box(Modifier.align(Alignment.CenterHorizontally)) { guide() }
            }
        }
    }
}

/** Panel that hosts a stack of rows. Settings, the guide and the lists all use it. */
@Composable
internal fun FeatureCard(content: @Composable ColumnScope.() -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), content = content)
    }
}

/** Icon on a tonal tile + short left-aligned line. Lives inside a panel. */
@Composable
internal fun FeatureRow(icon: ImageVector, textRes: Int, spacing: Dp = 14.dp) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            stringResource(textRes),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ReadyContent(
    state: UiState.Ready,
    engine: InstallEngine,
    onToggle: (SplitItem) -> Unit,
    onInstall: () -> Unit,
    onBack: () -> Unit,
) {
    val info = state.info
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val selectedItems = info.splits.filter { it.required || it.entryName in state.selected }
    // What the package weighs: the chosen APKs and any expansion files.
    val totalBytes = selectedItems.sumOf { it.size.coerceAtLeast(0) } + info.obbBytes
    val encrypted = ArchiveWarning.ENCRYPTED_ENTRIES in info.warnings
    val manifest = info.baseManifest
    val groups = SplitCategory.entries.mapNotNull { cat ->
        info.splits.filter { it.category == cat }.takeIf { it.isNotEmpty() }?.let { cat to it }
    }
    val allClear = info.warnings.isEmpty() && state.issues.none { it.level != IssueLevel.INFO }
    // The package usually names itself; failing that an installed copy does, and the file
    // name, tidied up, is the last resort.
    val installedLabel = remember(info.packageName) { info.packageName?.let { installedLabel(ctx, it) } }
    val title = info.appName ?: installedLabel ?: PackageTitle.fromFile(info.fileName, info.packageName)
    val summary = stringResource(
        R.string.selected_summary,
        selectedItems.size,
        Formatter.formatShortFileSize(ctx, totalBytes),
    )
    val canInstall = !encrypted && !Preflight.hasBlocker(state.issues)
    // A short screen is wide enough to show who it is and what to do side by side.
    val short = isShortScreen()

    val top: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack)
            MonoChip(info.format.label)
        }
    }
    val facts: @Composable () -> Unit = {
        Panel(Modifier.fillMaxWidth(), radius = if (short) 28.dp else 32.dp) {
            Column(
                Modifier.padding(if (short) 14.dp else 22.dp),
                verticalArrangement = Arrangement.spacedBy(if (short) 10.dp else 20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (short) 12.dp else 16.dp),
                ) {
                    InitialTile(
                        title,
                        size = if (short) 48.dp else 64.dp,
                        radius = if (short) 16.dp else 22.dp,
                        highlighted = true,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (short) 2.dp else 4.dp)) {
                        Text(
                            title,
                            fontSize = if (short) 20.sp else 24.sp,
                            lineHeight = if (short) 24.sp else 28.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.7).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        info.packageName?.let { pkg ->
                            Text(
                                pkg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(
                        Formatter.formatShortFileSize(ctx, totalBytes),
                        stringResource(R.string.stat_size),
                        Modifier.weight(1f),
                    )
                    StatTile(
                        manifest?.permissions?.size?.toString() ?: "—",
                        stringResource(R.string.stat_perms),
                        Modifier.weight(1f),
                    )
                    StatTile(
                        if (manifest?.minSdk != null && manifest.targetSdk != null)
                            "${manifest.minSdk}–${manifest.targetSdk}" else "—",
                        stringResource(R.string.detail_sdk),
                        Modifier.weight(1f),
                    )
                }
                SpecBlock(
                    version = info.versionName?.let { v -> info.versionCode?.let { "$v ($it)" } ?: v },
                    format = info.format,
                    arch = ArchSpec.of(info, state.selected),
                )
            }
        }
    }
    // Anything in the way, then what goes in.
    val checks: LazyListScope.() -> Unit = {
        if (allClear) {
            item(key = "clear") {
                Banner(
                    background = scheme.primary.copy(alpha = 0.10f),
                    border = scheme.primary.copy(alpha = 0.22f),
                ) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(scheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = scheme.onPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(stringResource(R.string.pf_ok_title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.pf_ok_desc), fontSize = 13.sp, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }

        items(info.warnings.toList(), key = { "warn_${it.name}" }) { w ->
            val bad = w == ArchiveWarning.ENCRYPTED_ENTRIES
            Banner(background = if (bad) scheme.errorContainer else scheme.surfaceContainerHighest) {
                Text(
                    stringResource(warningText(w)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (bad) scheme.onErrorContainer else scheme.onSurface,
                )
            }
        }

        itemsIndexed(state.issues, key = { i, _ -> "issue_$i" }) { _, issue ->
            val blocker = issue.level == IssueLevel.BLOCKER
            val (bg, fg) = when (issue.level) {
                IssueLevel.BLOCKER -> scheme.errorContainer to scheme.onErrorContainer
                IssueLevel.WARNING -> scheme.primary.copy(alpha = 0.12f) to scheme.onSurface
                IssueLevel.INFO -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
            }
            Banner(background = bg) {
                Icon(
                    when (issue.level) {
                        IssueLevel.BLOCKER -> Icons.Outlined.Block
                        IssueLevel.WARNING -> Icons.Outlined.WarningAmber
                        IssueLevel.INFO -> Icons.Outlined.Info
                    },
                    contentDescription = null,
                    tint = if (blocker) scheme.error else fg,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(issue.messageRes, *issue.args.toTypedArray()),
                    style = MaterialTheme.typography.bodySmall,
                    color = fg,
                )
            }
        }

        item(key = "components") {
            Panel(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.ready_components),
                        fontSize = 13.sp,
                        letterSpacing = 0.5.sp,
                        color = scheme.outline,
                    )
                    Text(stringResource(R.string.ready_auto), fontSize = 13.sp, color = scheme.onSurfaceVariant)
                }
                groups.forEach { (cat, list) ->
                    Text(
                        stringResource(categoryTitle(cat)),
                        Modifier.padding(start = 18.dp, top = 10.dp, bottom = 2.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.primary,
                    )
                    list.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(Modifier.padding(start = 56.dp), color = Hairline)
                        SplitRow(item, checked = item.required || item.entryName in state.selected, onToggle)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        item(key = "details") { DetailsCard(info, totalBytes) }
    }
    val installBar: @Composable (Modifier) -> Unit = { modifier ->
        FloatingBar(modifier) {
            Row(
                Modifier.fillMaxSize().padding(start = 22.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(summary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    EngineLine(engine)
                }
                PillButton(
                    stringResource(R.string.install),
                    onClick = onInstall,
                    enabled = canInstall,
                    horizontalPadding = if (short) 24.dp else 30.dp,
                )
            }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (short) {
            SideBySide(
                onBack = onBack,
                corner = { MonoChip(info.format.label) },
                left = { facts() },
                right = {
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = checks,
                    )
                    installBar(Modifier.fillMaxWidth().height(72.dp))
                },
            )
        } else {
            LazyColumn(
                Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ScreenPadding, end = ScreenPadding, top = 12.dp, bottom = FloatingBarClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "top") { top() }
                item(key = "info") { facts() }
                checks()
            }
            installBar(
                Modifier.align(Alignment.BottomCenter).widthIn(max = MaxContentWidth)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .fillMaxWidth().height(80.dp),
            )
        }
    }
}

/**
 * The short screen's layout, the same halves the install screen uses: who or how far on the
 * left, centred; what to read and press on the right.
 */
@Composable
private fun BoxScope.SideBySide(
    onBack: () -> Unit,
    corner: @Composable () -> Unit = {},
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.align(Alignment.TopStart).padding(start = CornerPadding, top = 12.dp)) {
        RoundIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack)
    }
    Box(
        Modifier.align(Alignment.TopEnd).padding(end = CornerPadding, top = 12.dp).height(44.dp),
        contentAlignment = Alignment.Center,
    ) { corner() }
    Row(
        Modifier.widthIn(max = SideBySideWidth + CornerGutter * 2).fillMaxSize()
            .padding(horizontal = CornerGutter, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            content = left,
        )
        Column(
            Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = right,
        )
    }
}

@Composable
private fun EngineLine(engine: InstallEngine) {
    val name = stringResource(
        when (engine) {
            InstallEngine.ROOTLESS -> R.string.engine_rootless
            InstallEngine.SHIZUKU -> R.string.engine_shizuku
            InstallEngine.ROOT -> R.string.engine_root
        }
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            Icons.Outlined.Bolt, null, Modifier.size(13.dp),
            tint = if (engine.isSilent) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(
                if (engine.isSilent) R.string.bar_engine_silent else R.string.bar_engine_dialog,
                name,
            ),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun deviceAbis(): List<String> = Build.SUPPORTED_ABIS.toList()

/** "64-bit · arm64-v8a", with a note for universal packages and for builds this device cannot run. */
@Composable
internal fun archText(format: ArchiveFormat, arch: ArchSpec): String {
    if (arch.abis.isEmpty()) {
        return stringResource(
            if (format == ArchiveFormat.APK) R.string.arch_none_apk else R.string.arch_none_split
        )
    }
    val running = arch.runningAbi(deviceAbis())
    val shown = running ?: arch.abis.first()
    val bits = stringResource(if (ArchSpec.is64Bit(shown)) R.string.arch_bits64 else R.string.arch_bits32)
    val base = "$bits · $shown"
    return when {
        running == null -> "$base · " + stringResource(R.string.arch_unsupported)
        // On its own line, or the end of the note wraps wherever the width runs out.
        arch.abis.size > 1 -> "$base\n" + stringResource(R.string.arch_universal, arch.abis.size)
        else -> base
    }
}

/** The two facts to check before and during an install: which version, built for which processor. */
@Composable
private fun SpecBlock(
    version: String?,
    format: ArchiveFormat,
    arch: ArchSpec,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SpecRow(stringResource(R.string.detail_version), version ?: "—", scheme.onSurface)
            SpecRow(
                stringResource(R.string.spec_arch),
                archText(format, arch),
                if (arch.unsupported(deviceAbis())) scheme.error else scheme.primary,
            )
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String, valueColor: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.alignByBaseline(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            Modifier.weight(1f).alignByBaseline(),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Three tiles share the width; on a narrow screen "1.7 MB" lost its unit, so
            // the value steps down in size until it fits.
            var size by remember(value) { mutableStateOf(20f) }
            Text(
                value,
                fontSize = size.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                softWrap = false,
                onTextLayout = { if (it.hasVisualOverflow && size > 11f) size -= 1f },
            )
            var labelSize by remember(label) { mutableStateOf(12f) }
            Text(
                label,
                fontSize = labelSize.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                onTextLayout = { if (it.hasVisualOverflow && labelSize > 9f) labelSize -= 0.5f },
            )
        }
    }
}

@Composable
private fun Banner(
    background: Color,
    border: Color = Color.Transparent,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = background,
        border = BorderStroke(1.dp, border),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            content()
        }
    }
}

@Composable
private fun QueueContent(
    state: UiState.Queued,
    onInstallAll: () -> Unit,
    engine: InstallEngine,
    onBack: () -> Unit,
    onReshowConfirm: () -> Unit,
    onCancelConfirm: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val installable = state.items.filter {
        it.status != QueueStatus.UNREADABLE && it.status != QueueStatus.SKIPPED
    }
    val totalBytes = installable.sumOf { it.weight() }
    val installed = installable.count { it.status == QueueStatus.INSTALLED }
    val retrying = state.items.any { it.status == QueueStatus.FAILED }

    // The row waiting on the user carries the buttons, so bring it out from under the bar.
    val list = rememberLazyListState()
    val waiting = state.items.indexOfFirst { it.awaitingConfirm }
    val short = isShortScreen()
    // What comes before the packages in the list: the header and the counter unless they sit
    // beside it, and the standard engine's note.
    val rowsBefore = (if (short) 0 else 2) + (if (engine.isSilent) 0 else 1)
    LaunchedEffect(waiting) {
        if (waiting >= 0) {
            delay(ROW_OPENS_MS)
            list.animateScrollToItem(rowsBefore + waiting)
        }
    }

    val top: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onBack)
            Text(stringResource(R.string.queue_title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(44.dp))
        }
    }
    val counter: @Composable () -> Unit = {
        Panel(Modifier.fillMaxWidth(), radius = 32.dp) {
            Column(
                Modifier.padding(
                    start = 24.dp, end = 24.dp,
                    top = if (short) 16.dp else 24.dp, bottom = if (short) 16.dp else 22.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(if (short) 12.dp else 18.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            installed.toString(),
                            fontSize = if (short) 52.sp else 68.sp,
                            lineHeight = if (short) 50.sp else 62.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-3).sp,
                        )
                        Text(
                            "／${installable.size}",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-1).sp,
                            color = scheme.outline,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(R.string.queue_completed), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(
                                R.string.queue_count,
                                installable.size,
                                Formatter.formatShortFileSize(ctx, totalBytes),
                            ),
                            fontSize = 13.sp,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    installable.forEach { item ->
                        val fraction = when (item.status) {
                            QueueStatus.INSTALLED, QueueStatus.FAILED -> 1f
                            QueueStatus.INSTALLING -> item.progress
                            else -> 0f
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(scheme.surfaceContainerHighest),
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(fraction)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (item.status == QueueStatus.FAILED) scheme.error
                                            else scheme.primary
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    // The standard engine's note, then the packages.
    val packages: LazyListScope.() -> Unit = {
        if (!engine.isSilent) {
            item(key = "note") {
                Banner(background = scheme.surfaceContainerHighest) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.queue_note_dialog),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(state.items, key = { it.uri.toString() }) { item ->
            QueueRow(item, onReshowConfirm, onCancelConfirm)
        }
    }
    val actionBar: @Composable (Modifier) -> Unit = { modifier ->
        FloatingBar(modifier) {
            Row(
                Modifier.fillMaxSize().padding(start = 22.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        if (state.items.any { it.awaitingConfirm }) stringResource(R.string.queue_awaiting_bar)
                        else if (state.running) stringResource(R.string.queue_installing)
                        else stringResource(R.string.queue_done_summary, installed, installable.size),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    EngineLine(engine)
                }
                PillButton(
                    stringResource(if (retrying) R.string.queue_retry_failed else R.string.queue_install_all),
                    onClick = onInstallAll,
                    enabled = !state.running && installed < installable.size,
                    horizontalPadding = 22.dp,
                )
            }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (short) {
            SideBySide(
                onBack = onBack,
                left = {
                    Text(
                        stringResource(R.string.queue_title),
                        Modifier.fillMaxWidth(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    counter()
                    actionBar(Modifier.fillMaxWidth().height(72.dp))
                },
                right = {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = list,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = packages,
                    )
                },
            )
        } else {
            LazyColumn(
                Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                state = list,
                contentPadding = PaddingValues(
                    start = ScreenPadding, end = ScreenPadding, top = 12.dp, bottom = FloatingBarClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "top") { top() }
                item(key = "counter") { counter() }
                packages()
            }
            actionBar(
                Modifier.align(Alignment.BottomCenter).widthIn(max = MaxContentWidth)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .fillMaxWidth().height(80.dp),
            )
        }
    }
}

/** Long enough for a row's buttons to finish opening, so the scroll knows its full height. */
private const val ROW_OPENS_MS = 320L

/** What a batch item weighs: its chosen APKs and any expansion files. */
private fun QueueItem.weight(): Long =
    info?.let { PackageSize.apkBytes(it.splits, entries) + it.obbBytes } ?: 0L

@Composable
private fun QueueRow(item: QueueItem, onReshowConfirm: () -> Unit, onCancelConfirm: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val active = item.status == QueueStatus.INSTALLING
    val failed = item.status == QueueStatus.FAILED || item.status == QueueStatus.UNREADABLE ||
        item.status == QueueStatus.SKIPPED
    Panel(
        Modifier.fillMaxWidth(),
        radius = 24.dp,
        color = if (active) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh,
        borderColor = when {
            active -> scheme.primary.copy(alpha = 0.30f)
            failed -> scheme.error.copy(alpha = 0.28f)
            else -> Color.Transparent
        },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            InitialTile(item.name, size = 44.dp, radius = 15.dp, highlighted = active)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (item.status == QueueStatus.PENDING) scheme.onSurfaceVariant else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Two packages can carry the same name; the file tells them apart.
                item.info?.fileName?.takeIf { it != item.name }?.let { fileName ->
                    Text(
                        PackageTitle.shorten(fileName),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val sub = item.info?.let { info ->
                    val bytes = item.weight()
                    info.format.label + "  ·  " + Formatter.formatShortFileSize(ctx, bytes)
                }
                if (sub != null) {
                    Text(
                        sub,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = scheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                item.info?.let { info ->
                    val arch = ArchSpec.of(info, item.entries)
                    Text(
                        archText(info.format, arch),
                        fontSize = 12.sp,
                        color = if (arch.unsupported(deviceAbis())) scheme.error else scheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    info.versionName?.let {
                        Text(
                            stringResource(R.string.version_value, it),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = scheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            when (item.status) {
                // The figure would sit at 99 while it is really the user being waited on.
                QueueStatus.INSTALLING -> if (item.awaitingConfirm) Text(
                    stringResource(R.string.queue_awaiting),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.primary,
                ) else RollingPercent(item.progress, 24.sp)
                QueueStatus.INSTALLED -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = scheme.primary)
                    Text(stringResource(R.string.queue_installed), fontSize = 13.sp, color = scheme.primary)
                }
                QueueStatus.FAILED, QueueStatus.UNREADABLE, QueueStatus.SKIPPED -> Surface(
                    shape = CircleShape,
                    color = scheme.error.copy(alpha = 0.14f),
                ) {
                    Text(
                        stringResource(queueStatusText(item.status)),
                        Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.error,
                    )
                }
                QueueStatus.PENDING -> Text(
                    stringResource(R.string.queue_pending),
                    fontSize = 13.sp,
                    color = scheme.outline,
                )
            }
        }
        item.dataCopied?.let { copied ->
            Text(
                stringResource(R.string.obb_copying, (copied * 100).toInt()),
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                fontSize = 13.sp,
                color = scheme.primary,
            )
        }
        AnimatedVisibility(
            item.awaitingConfirm,
            enter = fadeIn(tween(240)) + expandVertically(tween(240)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(200)),
        ) {
            ConfirmActions(
                reshowLabel = R.string.queue_confirm_reshow,
                cancelLabel = R.string.queue_confirm_cancel,
                enabled = !item.cancelling,
                onReshow = onReshowConfirm,
                onCancel = onCancelConfirm,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                height = 40.dp,
            )
        }
        item.message?.let { message ->
            Text(
                message,
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = scheme.error,
            )
        }
    }
}

private fun queueStatusText(status: QueueStatus): Int = when (status) {
    QueueStatus.PENDING -> R.string.queue_pending
    QueueStatus.INSTALLING -> R.string.queue_installing
    QueueStatus.INSTALLED -> R.string.queue_installed
    QueueStatus.FAILED -> R.string.queue_failed
    QueueStatus.UNREADABLE -> R.string.queue_unreadable
    QueueStatus.SKIPPED -> R.string.queue_skipped
}

/**
 * Everything the binary manifest gave us, folded away by default: the split
 * list is what the user came for, this is what they check when something
 * looks wrong.
 */
@Composable
private fun DetailsCard(info: ArchiveInfo, totalBytes: Long) {
    val ctx = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val manifest = info.baseManifest

    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.clickable { expanded = !expanded }.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.details),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                info.packageName?.let { DetailRow(R.string.detail_package, it) }
                info.versionName?.let { v ->
                    DetailRow(
                        R.string.detail_version,
                        info.versionCode?.let { "$v ($it)" } ?: v,
                    )
                }
                if (manifest?.minSdk != null && manifest.targetSdk != null) {
                    DetailRow(
                        R.string.detail_sdk,
                        stringResource(R.string.detail_sdk_value, manifest.minSdk, manifest.targetSdk),
                    )
                }
                if (info.nativeAbis.isNotEmpty()) {
                    DetailRow(R.string.detail_abi, info.nativeAbis.joinToString(", "))
                }
                DetailRow(R.string.detail_size, Formatter.formatShortFileSize(ctx, totalBytes))

                val permissions = manifest?.permissions.orEmpty()
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.detail_permissions, permissions.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    if (permissions.isEmpty()) stringResource(R.string.detail_none)
                    else permissions.joinToString("\n") { it.substringAfterLast('.') },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DetailRow(labelRes: Int, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SplitRow(item: SplitItem, checked: Boolean, onToggle: (SplitItem) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !item.required) { onToggle(item) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (checked) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(scheme.primary.copy(alpha = if (item.required) 0.55f else 1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = scheme.onPrimary)
            }
        } else {
            Box(Modifier.size(24.dp).border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape))
        }
        Column(Modifier.weight(1f)) {
            Text(
                prettyName(item),
                fontSize = 15.sp,
                color = if (checked) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.displayName,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = scheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            Formatter.formatShortFileSize(ctx, item.size.coerceAtLeast(0)),
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** How much longer the hand-over from counter to result takes than the base timings. */
private const val RESULT_PACE = 1.3f

private fun <T> paced(millis: Int, delay: Int = 0): TweenSpec<T> =
    tween((millis * RESULT_PACE).toInt(), (delay * RESULT_PACE).toInt())

private val UiState.isInstallFlow: Boolean
    get() = this is UiState.Installing || this is UiState.Confirming || this is UiState.Done

/** Reading a package: the mark, a sliding bar, and a line of status. */
@Composable
private fun WorkingContent(text: String) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 40.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LogoTile()
        Spacer(Modifier.height(36.dp))
        StripedProgress(null, Modifier.widthIn(max = 320.dp))
        Spacer(Modifier.height(20.dp))
        StatusLine(text)
    }
}

/** Landscape phones: too short to stack a screenful, wide enough to sit it side by side. */
@Composable
private fun isShortScreen(): Boolean = LocalConfiguration.current.screenHeightDp < 480

@Composable
internal fun LogoTile(size: Dp = 112.dp) {
    Surface(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(size * 0.32f),
        color = LocalAccent.current.logoBackground,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
    ) {
        Box(contentAlignment = Alignment.Center) { LogoMark(Modifier.size(size * 0.82f)) }
    }
}

@Composable
private fun StatusLine(text: String) {
    Text(
        text,
        fontSize = 15.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/**
 * Installing and its result, as one screen. The package stays put as the subject; when the
 * install ends the counter folds away, everything rises to make room, the mark turns into
 * the verdict and the actions come up from the bottom.
 */
@Composable
private fun InstallContent(
    state: UiState,
    engine: InstallEngine,
    onOpenApp: (String) -> Unit,
    onClose: () -> Unit,
    onReshowConfirm: () -> Unit,
    onCancelConfirm: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val done = state as? UiState.Done
    val installing = state as? UiState.Installing
    val subject = installing?.subject ?: (state as? UiState.Confirming)?.subject ?: done?.subject
    val compact = isShortScreen()

    // The counter's last reading, kept so it can still be drawn while it folds away.
    var reading by remember { mutableStateOf(installing) }
    if (installing != null) reading = installing

    // Once installed, Android knows the app's real name and icon.
    val installedPackage = done?.takeIf { it.success }?.packageName
    val installed = remember(installedPackage) { installedPackage?.let { installedLabel(ctx, it) } }
    // Loaded here and not in the background, so the mark does not pop in and then change.
    val appIcon = remember(installedPackage) {
        installedPackage?.let { pkg ->
            runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(288, 288).asImageBitmap() }.getOrNull()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // While counting, the block sits near the middle; the result starts near the top.
        val lead by animateDpAsState(
            when {
                compact -> 0.dp
                done != null -> 28.dp
                else -> ((maxHeight - 520.dp) / 2).coerceAtLeast(0.dp) + 12.dp
            },
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow / (RESULT_PACE * RESULT_PACE)),
            label = "lead",
        )
        Column(
            Modifier.widthIn(max = MaxContentWidth).fillMaxSize()
                .padding(
                    start = ScreenPadding, end = ScreenPadding, top = 12.dp,
                    bottom = if (compact) 12.dp else 24.dp,
                ),
        ) {
            // Who it is, its version card, the counter or confirmation, then what the result adds.
            val identity: @Composable () -> Unit = {
                AnimatedContent(
                    targetState = done?.success,
                    transitionSpec = {
                        (scaleIn(spring(dampingRatio = 0.6f, stiffness = 300f / (RESULT_PACE * RESULT_PACE)), initialScale = 0.6f) +
                            fadeIn(paced(220))) togetherWith fadeOut(paced(140)) using
                            // Clipping to the changing size would shave the rings as they grow.
                            SizeTransform(clip = false)
                    },
                    contentAlignment = Alignment.Center,
                    label = "mark",
                ) { success ->
                    when (success) {
                        null -> LogoTile(if (compact) 88.dp else 112.dp)
                        // Smaller than a stand-alone result, so that everything below can rise.
                        true -> ResultBadge(Icons.Outlined.Check, scheme.primary, compact, if (compact) 88.dp else 140.dp, if (compact) 48.dp else 80.dp, appIcon)
                        false -> ResultBadge(Icons.Outlined.Close, scheme.error, compact, if (compact) 88.dp else 140.dp, if (compact) 48.dp else 80.dp)
                    }
                }
                Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
                AnimatedVisibility(
                    done != null,
                    enter = expandVertically(paced(360)) + fadeIn(paced(360, delay = 80)),
                ) {
                    if (done != null) {
                        Text(
                            done.message,
                            Modifier.padding(bottom = if (compact) 8.dp else 12.dp),
                            fontSize = if (done.success) (if (compact) 28.sp else 34.sp) else (if (compact) 17.sp else 21.sp),
                            lineHeight = if (done.success) (if (compact) 34.sp else 40.sp) else (if (compact) 23.sp else 29.sp),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = if (done.success) (-1.2).sp else (-0.3).sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (subject != null) SubjectName(installed ?: subject.name, subject.fileName)
            }
            val spec: @Composable () -> Unit = {
                if (subject != null) {
                    SpecBlock(subject.version, subject.format, subject.arch, Modifier.widthIn(max = 360.dp))
                }
            }
            val working: @Composable () -> Unit = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!compact) Spacer(Modifier.height(20.dp))
                        val shown = reading
                        if (state is UiState.Confirming || shown == null) {
                            if (compact) Spacer(Modifier.height(12.dp))
                            StripedProgress(null, Modifier.widthIn(max = 320.dp))
                            Spacer(Modifier.height(if (compact) 10.dp else 20.dp))
                            StatusLine(stringResource(R.string.confirming))
                            val waiting = state as? UiState.Confirming
                            if (waiting != null) {
                                Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                                ConfirmActions(
                                    reshowLabel = R.string.confirm_reshow,
                                    cancelLabel = R.string.confirm_cancel,
                                    enabled = !waiting.cancelling,
                                    onReshow = onReshowConfirm,
                                    onCancel = onCancelConfirm,
                                    modifier = Modifier.widthIn(max = 360.dp),
                                    height = if (compact) 44.dp else 52.dp,
                                )
                            }
                        } else {
                            // A finished install reads 100 on its way out.
                            Counter(
                                if (done?.success == true) 1f else shown.progress,
                                shown.committing && done == null,
                                subject?.bytes ?: 0L,
                                if (done == null) shown.dataCopied else null,
                                if (compact) 64.sp else 80.sp,
                            )
                        }
                    }
            }
            val extras: @Composable () -> Unit = {
                if (done?.interrupted == true) {
                    Spacer(Modifier.height(16.dp))
                    InterruptedHint(engine)
                }
                if (done?.detail != null || done?.obbNote != null) {
                    Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
                    Panel(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(horizontal = 20.dp, vertical = if (compact) 10.dp else 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            done.detail?.let {
                                Text(
                                    it,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            done.obbNote?.let {
                                Text(it, fontSize = 13.sp, lineHeight = 19.sp, color = scheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (compact) {
                // Too short to stack: who it is on the left, what is happening on the right.
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) { identity() }
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        spec()
                        AnimatedVisibility(
                            done == null,
                            exit = shrinkVertically(paced(360)) + fadeOut(paced(180)),
                        ) { working() }
                        extras()
                    }
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(lead))
                    identity()
                    Spacer(Modifier.height(16.dp))
                    spec()
                    AnimatedVisibility(
                        done == null,
                        exit = shrinkVertically(paced(360)) + fadeOut(paced(180)),
                    ) { working() }
                    extras()
                }
            }
            AnimatedVisibility(
                done != null,
                enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 260f / (RESULT_PACE * RESULT_PACE))) { it * 2 } +
                    expandVertically(paced(320)) + fadeIn(paced(260)),
            ) {
                Row(
                    Modifier.padding(top = if (compact) 8.dp else 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val height = if (compact) 44.dp else 56.dp
                    PillButton(
                        stringResource(R.string.done),
                        onClick = onClose,
                        modifier = Modifier.weight(1f),
                        filled = false,
                        height = height,
                    )
                    val open = done?.takeIf { it.success }?.packageName
                    if (open != null) {
                        PillButton(
                            stringResource(R.string.open_app),
                            onClick = { onOpenApp(open) },
                            modifier = Modifier.weight(1.3f),
                            icon = Icons.AutoMirrored.Outlined.OpenInNew,
                            height = height,
                        )
                    }
                }
            }
        }
    }
}

/** Says that a system screen got in the way, and offers the way to stop it. */
@Composable
private fun InterruptedHint(engine: InstallEngine) {
    var help by remember { mutableStateOf(false) }
    if (help) SilentHelpDialog(engine) { help = false }
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                stringResource(R.string.silent_hint),
                Modifier.padding(end = 12.dp),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { help = true }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.silent_hint_action))
            }
        }
    }
}

/** The two ways out of waiting on the system's confirmation. */
@Composable
private fun ConfirmActions(
    reshowLabel: Int,
    cancelLabel: Int,
    enabled: Boolean,
    onReshow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(
            stringResource(reshowLabel),
            onClick = onReshow,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            height = height,
        )
        PillButton(
            stringResource(cancelLabel),
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            filled = false,
            height = height,
        )
    }
}

/** The name large, and the file it came from small, shortened in the middle. */
@Composable
private fun SubjectName(name: String, fileName: String) {
    Text(
        name,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    if (fileName.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(
            PackageTitle.shorten(fileName),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.outline,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The figure leads, with the bar, the three stages and the amount written under it. */
@Composable
private fun Counter(
    progress: Float,
    committing: Boolean,
    total: Long,
    dataCopied: Float?,
    figureSize: TextUnit,
) {
    val ctx = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RollingPercent(progress, figureSize, roll = committing)
        Spacer(Modifier.height(6.dp))
        StripedProgress(progress, Modifier.widthIn(max = 320.dp))
        Spacer(Modifier.height(16.dp))
        val step = when {
            progress >= 1f -> 2
            committing -> 1
            else -> 0
        }
        InstallSteps(step, Modifier.widthIn(max = 320.dp))
        if (dataCopied != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.obb_copying, (dataCopied * 100).toInt()),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
            )
        } else if (total > 0) {
            Spacer(Modifier.height(10.dp))
            val written = (total * (progress / ProgressPacer.WRITE_SHARE).coerceAtMost(1f)).toLong()
            Text(
                stringResource(
                    R.string.installing_bytes,
                    Formatter.formatShortFileSize(ctx, written),
                    Formatter.formatShortFileSize(ctx, total),
                ),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

/** The three stages of an install; [current] is the one under way, 2 meaning finished. */
@Composable
private fun InstallSteps(current: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val labels = listOf(R.string.step_write, R.string.step_system, R.string.step_done)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { index, label ->
            val done = index < current || current == labels.lastIndex
            val active = index == current && !done
            val fill by animateColorAsState(
                when {
                    done -> scheme.primary
                    active -> scheme.primary.copy(alpha = 0.16f)
                    else -> scheme.surfaceContainerHigh
                },
                tween(240),
                label = "step",
            )
            Surface(Modifier.weight(1f), shape = CircleShape, color = fill) {
                Row(
                    Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (done) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = scheme.onPrimary)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        stringResource(label),
                        fontSize = 12.sp,
                        fontWeight = if (active || done) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            done -> scheme.onPrimary
                            active -> scheme.primary
                            else -> scheme.outline
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Badge plus headline. On a short (landscape) screen they sit side by side so
 * nothing has to scroll under the action buttons.
 */
@Composable
private fun ResultHeader(
    icon: ImageVector,
    tone: Color,
    title: String,
    subtitle: String?,
    big: Boolean,
    compact: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val text: @Composable (Alignment.Horizontal, TextAlign) -> Unit = { align, textAlign ->
        Column(horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title,
                fontSize = if (big) (if (compact) 30.sp else 40.sp) else 22.sp,
                lineHeight = if (big) (if (compact) 33.sp else 42.sp) else 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = if (big) (-1.4).sp else (-0.4).sp,
                textAlign = textAlign,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = if (big) 16.sp else 15.sp,
                    lineHeight = 22.sp,
                    color = scheme.onSurfaceVariant,
                    textAlign = textAlign,
                )
            }
        }
    }
    if (compact) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            ResultBadge(icon, tone, compact = true)
            Box(Modifier.weight(1f, fill = false)) { text(Alignment.Start, TextAlign.Start) }
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            ResultBadge(icon, tone)
            text(Alignment.CenterHorizontally, TextAlign.Center)
        }
    }
}

/** Concentric rings around a solid rounded tile: the result of the whole flow, in one glance. */
@Composable
private fun ResultBadge(
    icon: ImageVector,
    tone: Color,
    compact: Boolean = false,
    box: Dp = if (compact) 140.dp else 220.dp,
    tile: Dp = if (compact) 72.dp else 112.dp,
    /** The installed app's icon; it takes the middle and the verdict moves to its corner. */
    appIcon: ImageBitmap? = null,
) {
    Box(Modifier.size(box), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 1.5.dp.toPx()
            drawCircle(tone.copy(alpha = 0.14f), radius = size.minDimension / 2f - w, style = Stroke(w))
            drawCircle(tone.copy(alpha = 0.28f), radius = size.minDimension * 0.382f, style = Stroke(w))
        }
        if (appIcon == null) {
            Surface(Modifier.size(tile), shape = RoundedCornerShape(tile * 0.357f), color = tone) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(tile / 2), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        } else {
            Box(Modifier.size(tile)) {
                Image(
                    appIcon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(tile * 0.31f)),
                )
                // A ring of background colour keeps the tick apart from icons of any colour.
                Surface(
                    Modifier.align(Alignment.BottomEnd).offset(x = tile * 0.12f, y = tile * 0.12f).size(tile * 0.4f),
                    shape = CircleShape,
                    color = tone,
                    border = BorderStroke(3.dp, MaterialTheme.colorScheme.background),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(tile * 0.22f), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun FailedContent(message: String, onPickFile: () -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.widthIn(max = MaxContentWidth).fillMaxSize()
            .padding(start = ScreenPadding, end = ScreenPadding, top = 12.dp, bottom = 24.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            ResultHeader(
                icon = Icons.Outlined.Close,
                tone = scheme.error,
                title = stringResource(R.string.install_failed),
                subtitle = message,
                big = false,
                compact = LocalConfiguration.current.screenHeightDp < 480,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(stringResource(R.string.done), onClick = onClose, modifier = Modifier.weight(1f), filled = false)
            PillButton(stringResource(R.string.pick_file), onClick = onPickFile, modifier = Modifier.weight(1.3f))
        }
    }
}

private fun categoryTitle(cat: SplitCategory): Int = when (cat) {
    SplitCategory.BASE -> R.string.group_base
    SplitCategory.ABI -> R.string.group_abi
    SplitCategory.DENSITY -> R.string.group_density
    SplitCategory.LANGUAGE -> R.string.group_language
    SplitCategory.FEATURE -> R.string.group_feature
    SplitCategory.UNKNOWN -> R.string.group_other
}

private fun warningText(w: ArchiveWarning): Int = when (w) {
    ArchiveWarning.HAS_OBB -> R.string.warn_obb
    ArchiveWarning.ENCRYPTED_ENTRIES -> R.string.warn_encrypted
    ArchiveWarning.NO_ABI_MATCH -> R.string.warn_no_abi
}

private fun prettyName(item: SplitItem): String = when (item.category) {
    SplitCategory.BASE -> "Base"
    SplitCategory.ABI -> item.config?.let(ArchSpec::abiName) ?: item.displayName
    SplitCategory.DENSITY -> item.config ?: item.displayName
    SplitCategory.LANGUAGE -> item.config?.let { c ->
        val lang = Locale.forLanguageTag(c.substringBefore('_')).getDisplayLanguage(Locale.getDefault())
        if (lang.isNotEmpty()) "$lang ($c)" else c
    } ?: item.displayName
    else -> item.displayName.removeSuffix(".apk")
}
