package com.kizakiworks.kizstall

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import kotlinx.coroutines.delay
import android.provider.Settings as AndroidSettings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizakiworks.kizstall.ui.MainNav
import com.kizakiworks.kizstall.ui.MainTab
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.MutatePriority
import kotlin.math.roundToInt
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.kizakiworks.kizstall.core.LaunchLook
import com.kizakiworks.kizstall.core.AppLanguage
import com.kizakiworks.kizstall.core.Accent
import com.kizakiworks.kizstall.core.Language
import com.kizakiworks.kizstall.core.LauncherIcon
import com.kizakiworks.kizstall.core.InstallHistory
import com.kizakiworks.kizstall.core.InstallRecord
import com.kizakiworks.kizstall.core.InstalledApp
import com.kizakiworks.kizstall.core.InstalledApps
import com.kizakiworks.kizstall.core.Settings
import com.kizakiworks.kizstall.install.ApksExporter
import com.kizakiworks.kizstall.install.DefaultInstaller
import com.kizakiworks.kizstall.install.ExportEvent
import com.kizakiworks.kizstall.install.ExportEvents
import com.kizakiworks.kizstall.install.ExportService
import com.kizakiworks.kizstall.install.InstallEngine
import com.kizakiworks.kizstall.install.InstallOptions
import com.kizakiworks.kizstall.install.Root
import com.kizakiworks.kizstall.install.RootState
import com.kizakiworks.kizstall.install.Shizuku
import com.kizakiworks.kizstall.install.ShizukuState
import com.kizakiworks.kizstall.install.Uninstaller
import com.kizakiworks.kizstall.ui.AppRoot
import com.kizakiworks.kizstall.ui.AppTheme
import com.kizakiworks.kizstall.ui.AppsScreen
import com.kizakiworks.kizstall.ui.HistoryScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.widget.Toast
import com.kizakiworks.kizstall.ui.InstallViewModel
import com.kizakiworks.kizstall.ui.OnboardingScreen
import com.kizakiworks.kizstall.ui.ReadingWidth
import com.kizakiworks.kizstall.ui.SettingsScreen
import com.kizakiworks.kizstall.ui.UiState

// Order matters: it decides which way a screen change slides.
private enum class Screen { MAIN, HISTORY, ONBOARDING }

class MainActivity : ComponentActivity() {

    private val vm: InstallViewModel by viewModels()
    private val settings by lazy { Settings(this) }

    private var externallyOpened = false
    private var pendingInstallAfterPermission = false

    private var screen by mutableStateOf(Screen.MAIN)
    private var installPermGranted by mutableStateOf(false)
    private var shizukuState by mutableStateOf(ShizukuState.NOT_INSTALLED)
    private var rootState by mutableStateOf(RootState.UNKNOWN)
    private var rootChecking by mutableStateOf(false)
    private var engine by mutableStateOf(InstallEngine.ROOTLESS)
    private var languageTick by mutableIntStateOf(0)
    private var defaultInstaller by mutableStateOf(false)
    private var defaultInstallerBusy by mutableStateOf(false)
    /** Why the default installer could not be set, long enough that a toast would cut it. */
    private var defaultInstallerNote by mutableStateOf<String?>(null)
    private var accent by mutableStateOf(Accent.DEFAULT)
    private var openAfterInstall by mutableStateOf(false)
    private var zipAliasEnabled by mutableStateOf(true)
    private var installOptions by mutableStateOf(InstallOptions.DEFAULT)
    private var history by mutableStateOf(emptyList<InstallRecord>())

    private var apps by mutableStateOf(emptyList<InstalledApp>())
    private var appsLoading by mutableStateOf(false)
    private var appsRefreshing by mutableStateOf(false)
    private var exportProgress by mutableStateOf<Float?>(null)
    private var pendingExport: InstalledApp? = null

    private val createExportFile =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val app = pendingExport
            pendingExport = null
            if (uri != null && app != null) {
                ensureNotificationPermission()
                exportProgress = 0f
                ExportService.start(this, app.packageName, uri)
            }
        }

    private val pickFiles =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) vm.loadQueue(uris)
        }

    private val unknownSources = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (packageManager.canRequestPackageInstalls() && pendingInstallAfterPermission) {
            pendingInstallAfterPermission = false
            vm.install()
        }
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SCREEN, screen.name)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before anything draws, so the window is never another theme's colour.
        setTheme(LaunchLook.theme(settings.accent))
        super.onCreate(savedInstanceState)
        LaunchLook.apply(this, settings.accent)
        // The UI is dark whatever the system theme, so the bars must be too,
        // or their icons turn dark-on-dark in the system's light mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        val incoming = intentUris(intent)
        externallyOpened = incoming.isNotEmpty()
        if (savedInstanceState == null && incoming.isNotEmpty()) {
            vm.loadQueue(incoming)
        }
        engine = settings.engine
        accent = settings.accent
        openAfterInstall = settings.openAfterInstall
        installOptions = settings.installOptions

        // A confirmation is opened from here and without NEW_TASK, so it joins this task and
        // is still on top after leaving and coming back. One that arrives while the app is in
        // the background waits, since Android would silently refuse to open it from there.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                vm.confirmRequest.filterNotNull().collect { request ->
                    vm.onConfirmLaunched(request.token)
                    runCatching { startActivity(Intent(request.intent)) }
                }
            }
        }

        lifecycleScope.launch {
            ExportEvents.events.collect { event ->
                when (event) {
                    is ExportEvent.Progress -> exportProgress = event.fraction
                    is ExportEvent.Finished -> {
                        exportProgress = null
                        Toast.makeText(
                            this@MainActivity,
                            if (event.success) Language.wrap(this@MainActivity).getString(R.string.export_done, event.label)
                            else Language.wrap(this@MainActivity).getString(R.string.export_failed, event.message.orEmpty()),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }
        // A file intent means the user came to install something — never
        // block that path with a tutorial.
        if (!externallyOpened && !settings.onboardingDone) screen = Screen.ONBOARDING
        // Changing language (or rotating) rebuilds the activity; stay on the same screen.
        savedInstanceState?.getString(KEY_SCREEN)
            ?.let { name -> runCatching { Screen.valueOf(name) }.getOrNull() }
            ?.let {
                screen = it
                if (it == Screen.HISTORY) history = InstallHistory(this).sortedNewestFirst()
            }

        setContent {
            Localized(languageTick) {
            AppTheme(accent) {
                // Reading the configuration makes this recompose when the language changes.
                val language = AppLanguage.matching(LocalConfiguration.current.locales[0])
                val changeLanguage: (AppLanguage) -> Unit = {
                    Language.set(this@MainActivity, it)
                    languageTick++
                }
                val state by vm.state.collectAsStateWithLifecycle()

                // Without this the system back gesture leaves the app from any
                // sub-screen or mid-flow state instead of stepping back. A
                // session opened from a file intent is the exception: there is
                // nowhere behind it to go.
                // The three tabs are pages of one pager: swipe or tap to move between them.
                val pagerState = rememberPagerState(pageCount = { MainTab.values().size })
                val scope = rememberCoroutineScope()
                // While an install is under way, back puts the app away without closing it, so
                // that the screen following the install is still there on return.
                val busy = state is UiState.Installing || state is UiState.Confirming ||
                    (state as? UiState.Queued)?.running == true
                val canGoBack = screen != Screen.MAIN || pagerState.currentPage != 0 ||
                    (state !is UiState.Home && !externallyOpened && !busy)
                // Left to the system, back finished the activity on some phones.
                BackHandler(enabled = busy && screen == Screen.MAIN && pagerState.currentPage == 0) {
                    moveTaskToBack(true)
                }
                BackHandler(enabled = canGoBack) {
                    when {
                        screen != Screen.MAIN -> screen = Screen.MAIN
                        pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
                        else -> vm.reset()
                    }
                }

                // A file arriving while Apps or Settings is showing must bring the install flow into view.
                LaunchedEffect(state is UiState.Home) {
                    if (state !is UiState.Home) {
                        screen = Screen.MAIN
                        pagerState.scrollToPage(0)
                    }
                }
                LaunchedEffect(pagerState.targetPage) {
                    if (pagerState.targetPage == MainTab.APPS.ordinal) ensureAppsLoaded()
                }

                LaunchedEffect(state) {
                    val done = state as? UiState.Done ?: return@LaunchedEffect
                    if (done.success && openAfterInstall && done.packageName != null) {
                        launchInstalled(done.packageName)
                    }
                }

                // The bar belongs to the three top-level tabs; the install flow has its own
                // action bar, so it slides away while one is under way.
                val navVisible = screen == Screen.MAIN &&
                    (pagerState.currentPage != 0 || state is UiState.Home)

                Box(Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            if (initialState == Screen.ONBOARDING || targetState == Screen.ONBOARDING) {
                                fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                            } else {
                                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                (slideInHorizontally(tween(360)) { dir * it / 4 } + fadeIn(tween(360))) togetherWith
                                    (slideOutHorizontally(tween(360)) { -dir * it / 4 } + fadeOut(tween(200)))
                            }
                        },
                        label = "screen",
                    ) { current ->
                    when (current) {
                        Screen.ONBOARDING -> OnboardingScreen(
                            language = language,
                            onLanguageChange = changeLanguage,
                            installPermissionGranted = installPermGranted,
                            onRequestPermission = ::openUnknownSourcesSettings,
                            onFinish = {
                                settings.onboardingDone = true
                                screen = Screen.MAIN
                            },
                        )

                        Screen.HISTORY -> ReadingWidth { HistoryScreen(
                            records = history,
                            onClear = { InstallHistory(this@MainActivity).clear(); history = emptyList() },
                            onBack = { screen = Screen.MAIN },
                        ) }

                        Screen.MAIN -> HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            // The flow screens carry their own actions; swiping away mid-install would only confuse.
                            userScrollEnabled = state is UiState.Home,
                            beyondViewportPageCount = 1,
                        ) { page ->
                            when (MainTab.values()[page]) {
                                MainTab.INSTALL -> AppRoot(
                                    state = state,
                                    onPickFile = { pickFiles.launch(arrayOf("*/*")) },
                                    onToggle = vm::toggle,
                                    onInstall = ::requestInstall,
                                    onOpenApp = ::launchInstalled,
                                    onClose = { if (externallyOpened) finish() else vm.reset() },
                                    onShowGuide = { screen = Screen.ONBOARDING },
                            language = language,
                            onLanguageChange = changeLanguage,
                                    onInstallQueue = ::requestQueueInstall,
                                    onReshowConfirm = vm::reshowConfirm,
                                    onCancelConfirm = vm::cancelConfirm,
                                    engine = engine,
                                )

                                MainTab.APPS -> ReadingWidth { AppsScreen(
                                    apps = apps,
                                    loading = appsLoading,
                                    refreshing = appsRefreshing,
                                    onRefresh = ::refreshApps,
                                    active = screen == Screen.MAIN && pagerState.currentPage == MainTab.APPS.ordinal,
                                    confirmUninstall = engine.isSilent,
                                    exportProgress = exportProgress,
                                    onExport = { app ->
                                        pendingExport = app
                                        createExportFile.launch(ApksExporter.suggestedFileName(app))
                                    },
                                    onUninstall = ::uninstallApps,
                                ) }

                                MainTab.SETTINGS -> ReadingWidth { SettingsScreen(
                                    engine = engine,
                                    shizukuState = shizukuState,
                                    rootState = rootState,
                                    rootChecking = rootChecking,
                                    openAfterInstall = openAfterInstall,
                                    zipAliasEnabled = zipAliasEnabled,
                                    accent = accent,
                                    options = installOptions,
                                    onEngineChange = {
                                        engine = it
                                        settings.engine = it
                                        // Probing costs a Magisk prompt, so it is tied to
                                        // the user asking for root rather than to startup.
                                        if (it == InstallEngine.ROOT && rootState != RootState.READY) checkRoot()
                                    },
                                    onOpenAfterChange = { openAfterInstall = it; settings.openAfterInstall = it },
                                    onZipAliasChange = { zipAliasEnabled = it; settings.zipAliasEnabled = it },
                                    onAccentChange = {
                                        accent = it
                                        settings.accent = it
                                        LaunchLook.apply(this@MainActivity, it)
                                    },
                            defaultInstaller = defaultInstaller,
                            defaultInstallerBusy = defaultInstallerBusy,
                            onDefaultInstallerChange = ::changeDefaultInstaller,
                                    onOptionsChange = { installOptions = it; settings.installOptions = it },
                                    onGrantShizuku = { Shizuku.requestPermission(SHIZUKU_REQUEST) },
                                    onCheckRoot = { checkRoot(refresh = true) },
                                    onOpenRootManager = {
                                        Root.managerPackage(this@MainActivity)
                                            ?.let { packageManager.getLaunchIntentForPackage(it) }
                                            ?.let { startActivity(it) }
                                    },
                                    onShowHistory = {
                                        history = InstallHistory(this@MainActivity).sortedNewestFirst()
                                        screen = Screen.HISTORY
                                    },
                                ) }
                            }
                        }
                    }
                    }

                    defaultInstallerNote?.let { note ->
                        AlertDialog(
                            onDismissRequest = { defaultInstallerNote = null },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            text = { Text(note, fontSize = 15.sp, lineHeight = 22.sp) },
                            confirmButton = {
                                TextButton(onClick = { defaultInstallerNote = null }) {
                                    Text(stringResource(R.string.silent_help_close))
                                }
                            },
                        )
                    }

                    AnimatedVisibility(
                        visible = navVisible,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = slideInVertically(tween(280)) { it } + fadeIn(tween(220)),
                        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
                    ) {
                        MainNav(
                            position = pagerState.currentPage + pagerState.currentPageOffsetFraction,
                            onDragStart = {
                                // An empty scroll takes over from any animation still running.
                                scope.launch { pagerState.scroll(MutatePriority.UserInput) { } }
                            },
                            onDragBy = { pages ->
                                val pageSize = pagerState.layoutInfo.pageSize + pagerState.layoutInfo.pageSpacing
                                pagerState.dispatchRawDelta(pages * pageSize)
                            },
                            onDragEnd = {
                                val nearest = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                    .roundToInt().coerceIn(0, MainTab.values().lastIndex)
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        nearest,
                                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                            },
                            onSelect = { picked ->
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        picked.ordinal,
                                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                            },
                            // Closer to the edge in landscape, where every row of height counts.
                            modifier = Modifier.navigationBarsPadding()
                                .padding(bottom = if (LocalConfiguration.current.screenHeightDp < 480) 12.dp else 24.dp),
                        )
                    }
                }
            }
        }
        }
    }

    override fun onResume() {
        super.onResume()
        installPermGranted = packageManager.canRequestPackageInstalls()
        shizukuState = Shizuku.state(this)
        rootState = Root.cachedState()
        // Choosing the Root engine already asked for root, so just find out. Once per
        // process: re-asking on every resume could loop with a manager's grant dialog.
        if (engine == InstallEngine.ROOT && rootState == RootState.UNKNOWN) checkRoot()
        zipAliasEnabled = settings.zipAliasEnabled
        // Read from Android each time: a system update can put the old default back.
        defaultInstaller = DefaultInstaller.isActive(this)
    }

    override fun onPause() {
        super.onPause()
        vm.screenCovered()
    }

    override fun onStop() {
        super.onStop()
        // The launcher icon follows the theme colour, but only once the user
        // has left: re-pointing the launcher alias under a visible task can
        // close it on some ROMs. A rotation also stops the activity without
        // the user leaving, hence the check; an unchanged colour is a no-op.
        if (!isChangingConfigurations) LauncherIcon.apply(this, settings.accent)
    }

    /**
     * Below Android 13 the activity is not reconfigured for an in-app language choice,
     * so the composition is handed a context in that language instead.
     */
    @Composable
    private fun Localized(tick: Int, content: @Composable () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            content()
            return
        }
        val configuration = LocalConfiguration.current
        val localized = remember(tick, configuration) { Language.wrap(this) }
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalConfiguration provides localized.resources.configuration,
            content = content,
        )
    }

    /** The switch shows what Android reports afterwards, not what was asked for. */
    private fun changeDefaultInstaller(enabled: Boolean) {
        if (defaultInstallerBusy) return
        defaultInstallerBusy = true
        lifecycleScope.launch {
            // Flipping the switch is the user asking for root, so probing here is expected.
            if (rootState != RootState.READY) rootState = Root.state(this@MainActivity, refresh = true)
            val outcome = if (rootState == RootState.READY) {
                DefaultInstaller.set(this@MainActivity, enabled)
            } else null
            val error = outcome?.error
            defaultInstaller = DefaultInstaller.isActive(this@MainActivity)
            defaultInstallerBusy = false

            val text = Language.wrap(this@MainActivity)
            val problem = when {
                rootState != RootState.READY -> text.getString(R.string.default_installer_needs_root)
                error != null -> text.getString(R.string.default_installer_failed, error)
                defaultInstaller != enabled -> text.getString(
                    R.string.default_installer_unchanged,
                    outcome?.resolvedTo ?: "?",
                )
                else -> null
            }
            // A problem is explained at length, so it gets a dialog; a toast showed two lines.
            if (problem != null) {
                defaultInstallerNote = problem
            } else {
                val done = if (enabled) R.string.default_installer_on else R.string.default_installer_off
                Toast.makeText(this@MainActivity, text.getString(done), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun checkRoot(refresh: Boolean = false) {
        if (rootChecking) return
        rootChecking = true
        lifecycleScope.launch {
            val began = SystemClock.elapsedRealtime()
            val state = Root.state(this@MainActivity, refresh)
            // A phone without root answers in a few milliseconds, which reads as a flicker
            // and not as a check that happened.
            delay((ROOT_CHECK_MIN_MS - (SystemClock.elapsedRealtime() - began)).coerceAtLeast(0L))
            rootState = state
            rootChecking = false
        }
    }

    /**
     * Preflight the two things an install needs: permission to install at
     * all, and (on 13+) permission to show the progress notification that
     * keeps the foreground service visible.
     */
    private fun requestInstall() {
        ensureNotificationPermission()
        if (engine.isSilent || packageManager.canRequestPackageInstalls()) {
            vm.install()
        } else {
            pendingInstallAfterPermission = true
            openUnknownSourcesSettings()
        }
    }

    private fun ensureAppsLoaded() {
        if (apps.isNotEmpty() || appsLoading) return
        appsLoading = true
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { InstalledApps.list(this@MainActivity) }
            apps = loaded
            appsLoading = false
        }
    }

    private fun refreshApps() {
        if (appsRefreshing || appsLoading) return
        appsRefreshing = true
        lifecycleScope.launch {
            val started = SystemClock.elapsedRealtime()
            apps = withContext(Dispatchers.IO) { InstalledApps.list(this@MainActivity) }
            // Reading the list is nearly instant; keep the spinner long enough to be seen.
            delay((MIN_REFRESH_MS - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(0))
            appsRefreshing = false
        }
    }

    /**
     * Runs one at a time: the rootless engine shows a system dialog per
     * package, and firing them all at once would stack the dialogs.
     */
    private fun uninstallApps(targets: List<InstalledApp>) {
        if (targets.isEmpty()) return
        lifecycleScope.launch {
            // Removing Kizstall ends this loop, so it goes last.
            targets.sortedBy { it.packageName == packageName }.forEach { app ->
                Uninstaller.uninstall(this@MainActivity, app.packageName, engine)
            }
            // The system dialog resolves after we return, so re-read rather
            // than assuming every target is gone.
            apps = withContext(Dispatchers.IO) { InstalledApps.list(this@MainActivity) }
        }
    }

    private fun requestQueueInstall() {
        ensureNotificationPermission()
        if (engine.isSilent || packageManager.canRequestPackageInstalls()) {
            vm.installQueue()
        } else {
            openUnknownSourcesSettings()
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openUnknownSourcesSettings() {
        unknownSources.launch(
            Intent(
                AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName"),
            )
        )
    }

    private fun launchInstalled(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
    }

    /**
     * Every Uri the sender handed over. ACTION_SEND_MULTIPLE and a
     * multi-select share both arrive as a clip data list, and taking only
     * the first would silently drop the rest.
     */
    private fun intentUris(intent: Intent): List<Uri> {
        intent.data?.let { return listOf(it) }

        val clip = intent.clipData
        if (clip != null && clip.itemCount > 0) {
            val fromClip = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it)?.uri }
            if (fromClip.isNotEmpty()) return fromClip
        }

        IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }

        return listOfNotNull(
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        )
    }

    private companion object {
        const val SHIZUKU_REQUEST = 1001
        const val MIN_REFRESH_MS = 600L
        const val KEY_SCREEN = "screen"
    }
}

/** How long "checking" stays on screen at least. */
private const val ROOT_CHECK_MIN_MS = 600L
