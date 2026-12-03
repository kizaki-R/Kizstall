package com.kizakiworks.kizstall.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kizakiworks.kizstall.core.AppLanguage
import androidx.compose.ui.graphics.graphicsLayer
import com.kizakiworks.kizstall.R
import kotlinx.coroutines.launch

/**
 * First-launch guide. Three pages, skippable, and the last page does real
 * work: priming the "install unknown apps" permission before the first
 * install ever needs it. Never shown when the app is opened via a file
 * intent — that user came here to install something, not to read.
 */
@Composable
fun OnboardingScreen(
    language: AppLanguage?,
    onLanguageChange: (AppLanguage) -> Unit,
    installPermissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onFinish: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val switch = rememberLanguageTransition(language, onLanguageChange)
    val fading = Modifier.graphicsLayer { alpha = switch.contentAlpha }

    Scaffold { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LanguageSwitch(switch.selected, switch.select)
                TextButton(onClick = onFinish, modifier = fading) { Text(stringResource(R.string.onboarding_skip)) }
            }

            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).then(fading)) { page ->
                when (page) {
                    0 -> ObPage(R.string.ob1_title, visual = { FormatChips() }) {
                        FeatureCard {
                            FeatureRow(Icons.Outlined.Fingerprint, R.string.feat_content)
                            FeatureRow(Icons.Outlined.Bolt, R.string.feat_stream)
                            FeatureRow(Icons.Outlined.WifiOff, R.string.feat_offline)
                        }
                    }
                    1 -> ObPage(R.string.ob2_title, visual = { ChooserCard() }) {
                        FeatureCard {
                            FeatureRow(Icons.Outlined.TouchApp, R.string.feat_open)
                            FeatureRow(Icons.Outlined.FolderOpen, R.string.feat_manual)
                            FeatureRow(Icons.Outlined.Tune, R.string.feat_auto)
                        }
                    }
                    else -> ObPage(R.string.ob3_title, visual = { ShieldBadge() }) {
                        FeatureCard {
                            FeatureRow(Icons.Outlined.Security, R.string.feat_perm)
                            FeatureRow(Icons.Outlined.CheckCircle, R.string.feat_confirm)
                            FeatureRow(Icons.Outlined.WifiOff, R.string.feat_offline)
                        }
                        Spacer(Modifier.height(20.dp))
                        PermissionBlock(installPermissionGranted, onRequestPermission)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(24.dp).then(fading),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i ->
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == pagerState.currentPage) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }
                val last = pagerState.currentPage == 2
                Button(onClick = {
                    if (last) onFinish()
                    else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }) {
                    Text(stringResource(if (last) R.string.onboarding_done else R.string.onboarding_next))
                }
            }
        }
    }
}

@Composable
private fun ObPage(
    titleRes: Int,
    visual: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        visual()
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        content()
    }
}

@Composable
private fun FormatChips() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("APK", "APKS", "XAPK", "APKM", "ZIP").forEach { label ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun ChooserCard() {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                "Kizstall_1.0.xapk",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
            )
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text(
                stringResource(R.string.ob2_chooser_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LogoTile(28.dp)
                Spacer(Modifier.size(10.dp))
                Text("Kizstall", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun ShieldBadge() {
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Security,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(32.dp),
        )
    }
}

@Composable
private fun PermissionBlock(granted: Boolean, onRequestPermission: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (granted) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        stringResource(R.string.ob3_granted),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        } else {
            Button(onClick = onRequestPermission) { Text(stringResource(R.string.ob3_grant)) }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(6.dp))
            Text(
                stringResource(R.string.ob3_hyperos),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
