package ua.kyiv.svitlo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ua.kyiv.svitlo.data.AppReleaseInfo
import ua.kyiv.svitlo.data.AppThemeMode
import ua.kyiv.svitlo.data.AppUpdater
import ua.kyiv.svitlo.data.Config
import ua.kyiv.svitlo.data.FetchResult
import ua.kyiv.svitlo.data.HistoryVersion
import ua.kyiv.svitlo.data.MirrorData
import ua.kyiv.svitlo.data.MirrorStatus
import ua.kyiv.svitlo.data.MirrorUiState
import ua.kyiv.svitlo.data.ScheduleMath
import ua.kyiv.svitlo.data.ScheduleRepository
import ua.kyiv.svitlo.data.ScheduleStore
import ua.kyiv.svitlo.data.UpdateDownloadState
import ua.kyiv.svitlo.ui.HistoryScreen
import ua.kyiv.svitlo.ui.MainScreen
import ua.kyiv.svitlo.ui.ScreenRoute
import ua.kyiv.svitlo.ui.SettingsScreen
import ua.kyiv.svitlo.ui.SvitloTheme
import ua.kyiv.svitlo.widget.ScheduleSyncWorker
import ua.kyiv.svitlo.widget.SvitloWidgetProvider
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var store: ScheduleStore
    private lateinit var repository: ScheduleRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        store = ScheduleStore(applicationContext)
        repository = ScheduleRepository(store)
        ScheduleSyncWorker.schedulePeriodic(applicationContext)

        setContent {
            SvitloAppRoot(
                appContext = applicationContext,
                store = store,
                repository = repository,
                onThemeEdgeToEdge = { dark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (dark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        },
                        navigationBarStyle = if (dark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        }
                    )
                },
                onOpenDtek = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(Config.DTEK_SITE_URL))
                    startActivity(intent)
                },
                onWidgetsDirty = {
                    SvitloWidgetProvider.updateAllWidgets(applicationContext)
                }
            )
        }
    }
}

@Composable
private fun SvitloAppRoot(
    appContext: Context,
    store: ScheduleStore,
    repository: ScheduleRepository,
    onThemeEdgeToEdge: (Boolean) -> Unit,
    onOpenDtek: () -> Unit,
    onWidgetsDirty: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentVersion = remember { AppUpdater.currentVersionName(appContext) }

    val initialCache = remember { store.readCache() }
    var data by remember { mutableStateOf<MirrorData?>(initialCache?.data) }
    var group by remember { mutableStateOf(store.getGroup()) }
    var address by remember { mutableStateOf(store.getAddress()) }
    var theme by remember { mutableStateOf(store.getTheme()) }
    var route by remember { mutableStateOf(ScreenRoute.MAIN) }
    var busy by remember { mutableStateOf(false) }
    var lastAttemptAt by remember { mutableLongStateOf(0L) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var historyVersions by remember { mutableStateOf<List<HistoryVersion>>(emptyList()) }
    var availableUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var updateBannerDismissed by remember { mutableStateOf(false) }
    var updateDownloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }

    var mirror by remember {
        mutableStateOf(
            if (initialCache != null) {
                MirrorUiState(
                    status = ScheduleMath.mirrorStatusOf(initialCache.data),
                    checkedAtMs = store.getLastCheckedAt().takeIf { it > 0L } ?: initialCache.fetchedAtMs,
                    lastUpdatedMs = initialCache.data.lastUpdatedEpochMs,
                    directStatus = if (initialCache.data.directSource) MirrorStatus.OK else MirrorStatus.IDLE
                )
            } else {
                MirrorUiState()
            }
        )
    }

    val isDark = when (theme) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    LaunchedEffect(isDark) {
        onThemeEdgeToEdge(isDark)
    }

    fun showToast(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun checkUpdates(manual: Boolean) {
        if (checkingUpdate) return
        checkingUpdate = true
        scope.launch {
            val found = AppUpdater.checkLatestRelease(currentVersion)
            availableUpdate = found
            if (found != null) updateBannerDismissed = false
            if (manual) {
                showToast(
                    if (found != null) "Доступна версія ${found.versionName}"
                    else "У вас найновіша версія ($currentVersion)"
                )
            }
            checkingUpdate = false
        }
    }

    fun startUpdateDownloadAndInstall() {
        val release = availableUpdate ?: return
        if (updateDownloadState is UpdateDownloadState.Downloading) return
        updateDownloadState = UpdateDownloadState.Downloading(0)
        scope.launch {
            val result = AppUpdater.downloadApk(appContext, release) { pct ->
                updateDownloadState = UpdateDownloadState.Downloading(pct)
            }
            result.onSuccess { apkFile ->
                updateDownloadState = UpdateDownloadState.Idle
                if (AppUpdater.canInstallPackages(appContext)) {
                    AppUpdater.launchApkInstaller(appContext, apkFile)
                } else {
                    pendingInstallFile = apkFile
                    showToast("Дозвольте встановлення оновлень для цього застосунку")
                    AppUpdater.openInstallPermissionSettings(appContext)
                }
            }.onFailure { err ->
                updateDownloadState = UpdateDownloadState.Error(
                    err.message ?: "Не вдалося завантажити оновлення"
                )
            }
        }
    }

    fun refresh(manual: Boolean) {
        if (busy) return
        busy = true
        lastAttemptAt = System.currentTimeMillis()
        mirror = mirror.copy(
            status = MirrorStatus.LOADING,
            message = "",
            directStatus = MirrorStatus.LOADING,
            directMessage = ""
        )
        scope.launch {
            when (val res = repository.fetchLatest()) {
                is FetchResult.Success -> {
                    data = res.cached.data
                    val nowMs = System.currentTimeMillis()
                    nowEpochMs = nowMs
                    val mirrorAgeOk = res.mirrorLastUpdatedMs > 0L &&
                        (nowMs - res.mirrorLastUpdatedMs) <= Config.MIRROR_STALE_MS
                    val mirrorSt = when {
                        !res.mirrorOk -> MirrorStatus.ERROR
                        mirrorAgeOk -> MirrorStatus.OK
                        else -> MirrorStatus.STALE
                    }
                    mirror = MirrorUiState(
                        status = mirrorSt,
                        message = res.mirrorError,
                        checkedAtMs = nowMs,
                        lastUpdatedMs = res.mirrorLastUpdatedMs,
                        directStatus = if (res.directOk) MirrorStatus.OK else MirrorStatus.ERROR,
                        directMessage = res.directError
                    )
                    historyVersions = store.readHistoryForGroup(group)
                    onWidgetsDirty()
                    if (manual) {
                        val toastMsg = when {
                            res.directOk && res.updatedSchedule -> "Оновлено напряму з ДТЕК / YASNO"
                            res.directOk -> "Актуально · перевірено напряму з ДТЕК / YASNO"
                            res.updatedSchedule -> "Оновлено з резервного дзеркала"
                            else -> "Без змін"
                        }
                        showToast(toastMsg)
                    }
                }
                is FetchResult.Failure -> {
                    mirror = mirror.copy(
                        status = MirrorStatus.ERROR,
                        message = res.message,
                        directStatus = MirrorStatus.ERROR,
                        directMessage = res.message
                    )
                    if (manual) {
                        showToast(res.message)
                    }
                }
            }
            busy = false
        }
    }

    // Initial load and silent GitHub update check on startup
    LaunchedEffect(Unit) {
        historyVersions = store.readHistoryForGroup(group)
        refresh(manual = false)
        checkUpdates(manual = false)
    }

    // Tick at every minute boundary so countdown & current-time bar stay live
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            val waitMs = 60_000L - (now % 60_000L) + 250L
            delay(waitMs)
            nowEpochMs = System.currentTimeMillis()
            if (nowEpochMs - lastAttemptAt >= Config.REFRESH_INTERVAL_MS) {
                refresh(manual = false)
            }
        }
    }

    // Resume: resume pending APK install if permission was just granted, and refresh stale schedule
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowEpochMs = System.currentTimeMillis()
                val pending = pendingInstallFile
                if (pending != null && pending.exists() && AppUpdater.canInstallPackages(appContext)) {
                    pendingInstallFile = null
                    AppUpdater.launchApkInstaller(appContext, pending)
                }
                if (nowEpochMs - lastAttemptAt >= Config.REFRESH_INTERVAL_MS) {
                    refresh(manual = false)
                }
                onWidgetsDirty()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = route != ScreenRoute.MAIN) {
        route = ScreenRoute.MAIN
    }

    SvitloTheme(themeMode = theme) {
        when (route) {
            ScreenRoute.MAIN -> MainScreen(
                data = data,
                mirror = mirror,
                group = group,
                address = address,
                busy = busy,
                nowEpochMs = nowEpochMs,
                availableUpdate = availableUpdate,
                showUpdateBanner = !updateBannerDismissed,
                updateDownloadState = updateDownloadState,
                snackbarHostState = snackbarHostState,
                onRefresh = { refresh(manual = true) },
                onInstallUpdate = { startUpdateDownloadAndInstall() },
                onDismissUpdate = { updateBannerDismissed = true },
                onOpenHistory = {
                    historyVersions = store.readHistoryForGroup(group)
                    route = ScreenRoute.HISTORY
                },
                onOpenDtek = onOpenDtek,
                onOpenSettings = { route = ScreenRoute.SETTINGS },
                onSegmentTap = { run ->
                    val range = ScheduleMath.rangeText(run)
                    val dur = ScheduleMath.fmtDuration(run.toMin - run.fromMin)
                    showToast("$range · ${ScheduleMath.stateText(run.state)} ($dur)")
                }
            )

            ScreenRoute.HISTORY -> HistoryScreen(
                group = group,
                address = address,
                versions = historyVersions,
                nowEpochMs = nowEpochMs,
                onBack = { route = ScreenRoute.MAIN }
            )

            ScreenRoute.SETTINGS -> SettingsScreen(
                data = data,
                selectedGroup = group,
                address = address,
                selectedTheme = theme,
                currentVersion = currentVersion,
                availableUpdate = availableUpdate,
                updateDownloadState = updateDownloadState,
                checkingUpdate = checkingUpdate,
                onAddressChange = { newAddress ->
                    address = newAddress
                    store.setAddress(newAddress)
                    onWidgetsDirty()
                },
                onSelectGroup = { newGroup ->
                    group = newGroup
                    store.setGroup(newGroup)
                    historyVersions = store.readHistoryForGroup(newGroup)
                    onWidgetsDirty()
                },
                onSelectTheme = { newTheme ->
                    theme = newTheme
                    store.setTheme(newTheme)
                    onWidgetsDirty()
                },
                onCheckUpdates = { checkUpdates(manual = true) },
                onInstallUpdate = { startUpdateDownloadAndInstall() },
                onOpenDtek = onOpenDtek,
                onBack = { route = ScreenRoute.MAIN }
            )
        }
    }
}
