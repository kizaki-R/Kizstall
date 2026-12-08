package com.kizakiworks.kizstall.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kizakiworks.kizstall.BuildConfig
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.Accent
import com.kizakiworks.kizstall.install.InstallEngine
import com.kizakiworks.kizstall.install.InstallOptions
import com.kizakiworks.kizstall.install.RootState
import com.kizakiworks.kizstall.install.ShizukuState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    engine: InstallEngine,
    shizukuState: ShizukuState,
    rootState: RootState,
    rootChecking: Boolean,
    openAfterInstall: Boolean,
    zipAliasEnabled: Boolean,
    accent: Accent,
    options: InstallOptions,
    onEngineChange: (InstallEngine) -> Unit,
    onOpenAfterChange: (Boolean) -> Unit,
    onZipAliasChange: (Boolean) -> Unit,
    onAccentChange: (Accent) -> Unit,
    defaultInstaller: Boolean,
    defaultInstallerBusy: Boolean,
    onDefaultInstallerChange: (Boolean) -> Unit,
    onOptionsChange: (InstallOptions) -> Unit,
    onGrantShizuku: () -> Unit,
    onCheckRoot: () -> Unit,
    onOpenRootManager: () -> Unit,
    onShowHistory: () -> Unit,
) {
    var silentHelp by remember { mutableStateOf(false) }
    if (silentHelp) SilentHelpDialog(engine) { silentHelp = false }

    Scaffold(
        topBar = {
            ScreenHeader(stringResource(R.string.settings), onBack = null)
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp),
        ) {
            SectionTitle(R.string.settings_engine)
            FeatureCard {
                EngineOption(
                    selected = engine == InstallEngine.ROOTLESS,
                    titleRes = R.string.engine_rootless,
                    descRes = R.string.engine_rootless_desc,
                    onClick = { onEngineChange(InstallEngine.ROOTLESS) },
                )
                EngineOption(
                    selected = engine == InstallEngine.SHIZUKU,
                    titleRes = R.string.engine_shizuku,
                    descRes = R.string.engine_shizuku_desc,
                    onClick = { onEngineChange(InstallEngine.SHIZUKU) },
                )
                Row(
                    Modifier.fillMaxWidth().padding(start = 46.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(shizukuStatusText(shizukuState)),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (shizukuState == ShizukuState.READY)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (shizukuState == ShizukuState.NOT_AUTHORIZED) {
                        Button(onClick = onGrantShizuku) {
                            Text(stringResource(R.string.shizuku_grant))
                        }
                    }
                }
                EngineOption(
                    selected = engine == InstallEngine.ROOT,
                    titleRes = R.string.engine_root,
                    descRes = R.string.engine_root_desc,
                    onClick = { onEngineChange(InstallEngine.ROOT) },
                )
                Column(Modifier.fillMaxWidth().padding(start = 46.dp, bottom = 8.dp)) {
                    Text(
                        stringResource(
                            if (rootChecking) R.string.root_checking else rootStatusText(rootState)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (rootState == RootState.READY)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Kept in place while it checks, so the card does not jump twice.
                    if (rootState != RootState.READY) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (rootState == RootState.NOT_AUTHORIZED && !rootChecking) {
                                TextButton(onClick = onOpenRootManager) {
                                    Text(stringResource(R.string.root_open_manager))
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            Button(onClick = onCheckRoot, enabled = !rootChecking) {
                                Text(stringResource(R.string.root_check))
                            }
                        }
                    }
                }
                if (engine.isSilent) {
                    TextButton(onClick = { silentHelp = true }, modifier = Modifier.padding(start = 34.dp)) {
                        Text(stringResource(R.string.silent_help_title))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.settings_behaviour)
            FeatureCard {
                SwitchRow(
                    titleRes = R.string.settings_open_after,
                    descRes = R.string.settings_open_after_desc,
                    checked = openAfterInstall,
                    onCheckedChange = onOpenAfterChange,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onShowHistory)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.history),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.settings_accent)
            FeatureCard {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Accent.values().forEach { option ->
                        AccentSwatch(option, selected = option == accent) { onAccentChange(option) }
                    }
                }
                Text(
                    stringResource(R.string.settings_accent_desc),
                    Modifier.padding(top = 4.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.settings_advanced)
            Text(
                stringResource(R.string.settings_advanced_note),
                Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FeatureCard {
                SwitchRow(
                    R.string.opt_as_system, R.string.opt_as_system_desc,
                    options.asSystem, engine == InstallEngine.ROOT,
                ) { onOptionsChange(options.copy(asSystem = it)) }
                SwitchRow(
                    R.string.opt_downgrade, R.string.opt_downgrade_desc,
                    options.allowDowngrade, engine.isSilent,
                ) { onOptionsChange(options.copy(allowDowngrade = it)) }
                SwitchRow(
                    R.string.opt_grant, R.string.opt_grant_desc,
                    options.grantAllPermissions, engine.isSilent,
                ) { onOptionsChange(options.copy(grantAllPermissions = it)) }
                SwitchRow(
                    R.string.opt_test, R.string.opt_test_desc,
                    options.allowTestOnly, engine.isSilent,
                ) { onOptionsChange(options.copy(allowTestOnly = it)) }
                SwitchRow(
                    R.string.opt_bypass, R.string.opt_bypass_desc,
                    options.bypassLowTargetSdk, engine.isSilent,
                ) { onOptionsChange(options.copy(bypassLowTargetSdk = it)) }
                InstallerSourceRow(
                    current = options.installerPackage,
                    enabled = engine.isSilent,
                    onChange = { onOptionsChange(options.copy(installerPackage = it)) },
                )
            }

            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.settings_integration)
            FeatureCard {
                SwitchRow(
                    titleRes = R.string.settings_default_installer,
                    descRes = R.string.settings_default_installer_desc,
                    checked = defaultInstaller,
                    enabled = !defaultInstallerBusy,
                    onCheckedChange = onDefaultInstallerChange,
                )
                SwitchRow(
                    titleRes = R.string.settings_zip_alias,
                    descRes = R.string.settings_zip_alias_desc,
                    checked = zipAliasEnabled,
                    onCheckedChange = onZipAliasChange,
                )
            }

            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.settings_about)
            FeatureCard {
                // The browser does the loading; this app still has no network permission.
                val uriHandler = LocalUriHandler.current
                AboutRow(
                    R.string.about_version,
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    onClickLabel = stringResource(R.string.about_open_releases),
                    onClick = { runCatching { uriHandler.openUri(RELEASES_URL) } },
                )
                AboutRow(R.string.about_package, BuildConfig.APPLICATION_ID)
                Text(
                    stringResource(R.string.about_no_network),
                    Modifier.padding(top = 8.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { runCatching { uriHandler.openUri(AUTHOR_URL) } },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Text(stringResource(R.string.about_author_github))
                }
            }

            // Clears the floating navigation bar.
            Spacer(Modifier.height(120.dp))
        }
    }
}

@Composable
private fun AccentSwatch(accent: Accent, selected: Boolean, onClick: () -> Unit) {
    val color = accent.swatch()
    val name = stringResource(accentName(accent))
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.Black.copy(alpha = 0.75f))
            }
        }
        Text(
            name,
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun accentName(accent: Accent): Int = when (accent) {
    Accent.TEAL -> R.string.accent_teal
    Accent.COBALT -> R.string.accent_cobalt
    Accent.VIOLET -> R.string.accent_violet
    Accent.CORAL -> R.string.accent_coral
}

@Composable
private fun AboutRow(
    labelRes: Int,
    value: String,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val click = if (onClick == null) Modifier
    else Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick)
    Row(
        Modifier.fillMaxWidth().then(click).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(110.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionTitle(res: Int) {
    Text(
        stringResource(res),
        Modifier.padding(bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun EngineOption(selected: Boolean, titleRes: Int, descRes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 8.dp)) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(descRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    titleRes: Int,
    descRes: Int,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 10.dp)
            .alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(descRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun InstallerSourceRow(current: String?, enabled: Boolean, onChange: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val alpha = if (enabled) 1f else 0.4f
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { open = true }
                .padding(vertical = 10.dp)
                .alpha(alpha),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.opt_installer), style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (current == InstallOptions.PLAY_STORE) PLAY_NAME
                    else stringResource(R.string.opt_installer_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.opt_installer_none)) },
                onClick = { onChange(null); open = false },
            )
            DropdownMenuItem(
                text = { Text(PLAY_NAME) },
                onClick = { onChange(InstallOptions.PLAY_STORE); open = false },
            )
        }
    }
}

private const val AUTHOR_URL = "https://github.com/kizaki-R"
private const val RELEASES_URL = "https://github.com/kizaki-R/Kizstall/releases"

/** A brand name, the same in every language. */
private const val PLAY_NAME = "Google Play"

private fun rootStatusText(state: RootState): Int = when (state) {
    RootState.UNKNOWN -> R.string.root_unknown
    RootState.NOT_AVAILABLE -> R.string.root_not_available
    RootState.NOT_AUTHORIZED -> R.string.root_not_authorized
    RootState.READY -> R.string.root_ready
}

private fun shizukuStatusText(state: ShizukuState): Int = when (state) {
    ShizukuState.NOT_INSTALLED -> R.string.shizuku_not_installed
    ShizukuState.NOT_RUNNING -> R.string.shizuku_not_running
    ShizukuState.NOT_AUTHORIZED -> R.string.shizuku_not_authorized
    ShizukuState.READY -> R.string.shizuku_ready
}
