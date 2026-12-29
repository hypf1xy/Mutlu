package com.hafif.launcher

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.di.AppContainer
import com.hafif.launcher.extended.LocalExtendedFeatureProvider
import com.hafif.launcher.platform.CrashRecorder
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.LauncherAction
import com.hafif.launcher.platform.LauncherActionDispatcher
import com.hafif.launcher.platform.LocaleHelper
import com.hafif.launcher.platform.NotificationDotService
import com.hafif.launcher.platform.NotificationBadgeMode
import com.hafif.launcher.platform.WidgetProviderOption
import com.hafif.launcher.ui.AnchorRect
import com.hafif.launcher.ui.LauncherStateHolder
import com.hafif.launcher.ui.components.AppIconTile
import com.hafif.launcher.ui.components.IconStyleState
import com.hafif.launcher.ui.components.LocalIconStyle
import com.hafif.launcher.ui.components.LocalNotificationBadgeState
import com.hafif.launcher.ui.components.NotificationBadgeState
import com.hafif.launcher.ui.drawer.AppDrawerSheet
import com.hafif.launcher.ui.home.WidgetPickerDialog
import com.hafif.launcher.ui.home.WorkspaceScreen
import com.hafif.launcher.ui.home.hitTestExternalDragCell
import com.hafif.launcher.ui.search.SearchOverlay
import com.hafif.launcher.ui.settings.QuickMenuDialog
import com.hafif.launcher.ui.settings.RenameDialog
import com.hafif.launcher.ui.settings.SettingsScreen
import com.hafif.launcher.ui.settings.SwipeUpAppPickerDialog
import com.hafif.launcher.ui.theme.LauncherTheme
import com.hafif.launcher.ui.theme.LocalLauncherDensity
import com.hafif.launcher.ui.theme.LocalMotionProfile
import com.hafif.launcher.ui.theme.resolveDensitySpec
import com.hafif.launcher.ui.theme.resolveMotionProfile
import java.util.function.Consumer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private data class PendingWidget(val widgetId: Int, val option: WidgetProviderOption, val pinRequest: LauncherApps.PinItemRequest? = null)

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer
    private lateinit var stateHolder: LauncherStateHolder

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapBaseContext(newBase))
    }

    override fun onStart() {
        super.onStart()
        if (::container.isInitialized) {
            container.widgetHost.startListening()
            container.torchController.start()
        }
    }

    override fun onStop() {
        if (::container.isInitialized) {
            container.widgetHost.stopListening()
            container.torchController.stop()
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::stateHolder.isInitialized) {
            if (intent.hasCategory(Intent.CATEGORY_HOME)) {
                stateHolder.onHomeIntent()
            }
            stateHolder.onPinItemIntent(intent)
            handleLauncherActionIntent(intent)
        }
    }

    private fun handleLauncherActionIntent(intent: Intent?) {
        val action = LauncherActionDispatcher.parse(intent) ?: return
        if (action == LauncherAction.Restart) {
            stateHolder.triggerRestartLauncher()
        } else {
            LauncherActionDispatcher.toGestureAction(action)?.let { gesture ->
                stateHolder.executeControlPanelAction(gesture)
            }
        }
        LauncherActionDispatcher.markConsumed(intent)
    }

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        // Compose BOM 2026.12.00 (foundation 1.13.1) & 1.14.0-alpha02 gecici cozumu:
        // Upstream issues: #595522902 (sutun degisimi), #593139463 & #599870754 (stickyHeader cokmesi).
        // Her Compose BOM yukseltmesinde kaldirilabilirligi test edilmelidir.
        ComposeFoundationFlags.isPreferDefaultCacheWindowOverPrefetchStrategyLazyGrid = false
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CrashRecorder.install(applicationContext)

        container = AppContainer(applicationContext)
        stateHolder = LauncherStateHolder(
            context = applicationContext,
            rustCore = container.rustCore,
            appsManager = container.appsManager,
            iconCache = container.iconCache,
            iconPackManager = container.iconPackManager,
            widgetHost = container.widgetHost,
            uiPrefs = container.uiPrefs,
            torchController = container.torchController,
            stateFile = container.stateFile,
        )
        stateHolder.initialize()
        stateHolder.onPinItemIntent(intent)
        handleLauncherActionIntent(intent)
        container.extendedFeatures.initialize(
            context = applicationContext,
            coordinator = container.rustCore.txCoordinator,
            stateFile = container.stateFile,
            onExternalSnapshot = stateHolder::applyExternalSnapshot,
        )

        setContent {
            val uiState by stateHolder.uiState.collectAsStateWithLifecycle()
            val activeNotifPackages by NotificationDotService.activePackages.collectAsStateWithLifecycle()
            val activeNotifCounts by NotificationDotService.activePackageCounts.collectAsStateWithLifecycle()
            val settings = uiState.state?.settings
            val lifecycleOwner = LocalLifecycleOwner.current
            var pendingWidget by remember { mutableStateOf<PendingWidget?>(null) }

            val roleLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) {
                stateHolder.refreshRuntimeStatuses()
            }

            val configureWidgetLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) { result ->
                val pending = pendingWidget
                pendingWidget = null
                if (pending != null) {
                    if (result.resultCode == Activity.RESULT_OK) {
                        val stackTarget = uiState.stackTargetHomeItemId
                        if (stackTarget != null) {
                            stateHolder.addWidgetToStack(stackTarget, pending.widgetId, pending.option.info.provider)
                        } else {
                            stateHolder.placeBoundWidget(
                                pending.widgetId,
                                pending.option.info.provider,
                                pending.option.spanX,
                                pending.option.spanY,
                            )
                        }
                    } else {
                        container.widgetHost.deleteWidgetId(pending.widgetId)
                    }
                }
            }

            val bindWidgetLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) { result ->
                val pending = pendingWidget ?: return@rememberLauncherForActivityResult
                if (result.resultCode == Activity.RESULT_OK) {
                    val pinReq = pending.pinRequest
                    if (pinReq != null) {
                        val extras = Bundle().apply {
                            putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, pending.widgetId)
                        }
                        if (!runCatching { pinReq.accept(extras) }.getOrDefault(false)) {
                            pendingWidget = null
                            container.widgetHost.deleteWidgetId(pending.widgetId)
                            stateHolder.showBindDenied()
                            return@rememberLauncherForActivityResult
                        }
                    }
                    val cfgIntent = container.widgetHost.createConfigureIntent(pending.widgetId, pending.option.info)
                    if (cfgIntent != null) {
                        runCatching { configureWidgetLauncher.launch(cfgIntent) }.onFailure {
                            pendingWidget = null
                            container.widgetHost.deleteWidgetId(pending.widgetId)
                            stateHolder.showWidgetLaunchFailed()
                        }
                    } else {
                        pendingWidget = null
                        val stackTarget = uiState.stackTargetHomeItemId
                        if (stackTarget != null) {
                            stateHolder.addWidgetToStack(stackTarget, pending.widgetId, pending.option.info.provider)
                        } else {
                            stateHolder.placeBoundWidget(
                                pending.widgetId,
                                pending.option.info.provider,
                                pending.option.spanX,
                                pending.option.spanY,
                            )
                        }
                    }
                } else {
                    pendingWidget = null
                    container.widgetHost.deleteWidgetId(pending.widgetId)
                    stateHolder.showBindDenied()
                }
            }

            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
            ) { uri ->
                if (uri != null) stateHolder.exportBackupToUri(uri)
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) stateHolder.importBackupFromUri(uri)
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        stateHolder.refreshRuntimeStatuses()
                        container.extendedFeatures.onResume()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            var liveDrawerDragApp by remember { mutableStateOf<AppCatalogEntry?>(null) }
            var liveDrawerDragRootPos by remember { mutableStateOf<Offset?>(null) }
            var workspaceGridBounds by remember { mutableStateOf<AnchorRect?>(null) }

            val hasOuterOverlay = !uiState.settingsOpen && (
                liveDrawerDragApp != null ||
                    uiState.renameTarget != null ||
                    uiState.swipeUpPickerSource != null ||
                    uiState.contextMenuTarget != null ||
                    uiState.controlPanelOpen ||
                    uiState.widgetPickerOpen ||
                    uiState.pageManagerOpen ||
                    uiState.workspaceMenuOpen ||
                    uiState.editingBuiltinWidgetItemId != null ||
                    uiState.editingWidgetId != null ||
                    uiState.openFolder != null ||
                    uiState.draggingHomeItem != null ||
                    uiState.draggingDrawerApp != null ||
                    uiState.searchOpen ||
                    uiState.drawerOpen
                )

            BackHandler(enabled = hasOuterOverlay) {
                when {
                    liveDrawerDragApp != null -> {
                        liveDrawerDragApp = null
                        liveDrawerDragRootPos = null
                    }
                    uiState.renameTarget != null -> stateHolder.dismissRenameDialog()
                    uiState.swipeUpPickerSource != null -> stateHolder.dismissSwipeUpPicker()
                    uiState.contextMenuTarget != null -> stateHolder.closeContextMenu()
                    uiState.controlPanelOpen -> stateHolder.setControlPanelOpen(false)
                    uiState.widgetPickerOpen -> stateHolder.closeWidgetPicker()
                    uiState.pageManagerOpen -> stateHolder.setPageManagerOpen(false)
                    uiState.workspaceMenuOpen -> stateHolder.setWorkspaceMenuOpen(false)
                    uiState.editingBuiltinWidgetItemId != null -> stateHolder.setEditingBuiltinWidgetItemId(null)
                    uiState.editingWidgetId != null -> stateHolder.setEditingWidgetId(null)
                    uiState.openFolder != null -> stateHolder.openFolder(null)
                    uiState.draggingHomeItem != null || uiState.draggingDrawerApp != null -> stateHolder.cancelDragging()
                    uiState.searchOpen -> stateHolder.setSearchOpen(false)
                    uiState.drawerOpen -> stateHolder.setDrawerOpen(false)
                }
            }

            LaunchedEffect(uiState.statusMessage) {
                if (uiState.statusMessage != null) {
                    delay(2600L)
                    stateHolder.clearStatusMessage()
                }
            }

            val iconStyle = IconStyleState(
                epoch = uiState.iconThemeEpoch,
                styleSignature = uiState.iconStyleSignature,
                activePack = uiState.activeIconPack,
                scalePercent = settings?.iconScalePercent?.toInt() ?: 100,
                themedIcons = settings?.themedIcons ?: false,
                adaptiveNormalizeIcons = uiState.adaptiveNormalizeIcons,
                hideAllLabels = uiState.hideAllLabels,
            )
            val motionProfile = remember(uiState.animationPreset, uiState.animationSpeedPercent) {
                resolveMotionProfile(uiState.animationPreset, uiState.animationSpeedPercent)
            }
            val densitySpec = remember(uiState.uiDensityScale, uiState.dockBottomOffsetDp) {
                resolveDensitySpec(uiState.uiDensityScale, uiState.dockBottomOffsetDp)
            }
            var crossWindowBlurSupported by remember {
                mutableStateOf(
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        windowManager.isCrossWindowBlurEnabled,
                )
            }
            DisposableEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val listener = Consumer<Boolean> { enabled ->
                        crossWindowBlurSupported = enabled
                    }
                    windowManager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
                    onDispose {
                        windowManager.removeCrossWindowBlurEnabledListener(listener)
                    }
                } else {
                    onDispose {}
                }
            }

            val scope = rememberCoroutineScope()
            val density = LocalDensity.current
            val screenHeightPx = with(density) {
                LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(600f)
            }
            // 1:1 finger tracking: drag range matches sheet translation distance (0.85 * height)
            val drawerDragRangePx = screenHeightPx * 0.85f
            val drawerProgress = remember { Animatable(if (uiState.drawerOpen) 1f else 0f) }
            var isDraggingDrawer by remember { mutableStateOf(false) }

            LaunchedEffect(uiState.drawerOpen, motionProfile) {
                if (isDraggingDrawer) return@LaunchedEffect
                val target = if (uiState.drawerOpen) 1f else 0f
                if (motionProfile.reduced) {
                    drawerProgress.snapTo(target)
                } else {
                    drawerProgress.animateTo(
                        targetValue = target,
                        animationSpec = if (uiState.drawerOpen) {
                            motionProfile.springSpec(dampingMultiplier = 1.0f, stiffnessMultiplier = 1.0f)
                        } else {
                            motionProfile.springSpec(dampingMultiplier = 1.06f, stiffnessMultiplier = 1.15f)
                        },
                    )
                }
            }

            val onDrawerPullDelta: (Float) -> Unit = remember(drawerDragRangePx) {
                { deltaY ->
                    isDraggingDrawer = true
                    val next = (drawerProgress.value - deltaY / drawerDragRangePx).coerceIn(0f, 1f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        drawerProgress.snapTo(next)
                    }
                }
            }
            val onDrawerPullSettle: (Float) -> Unit = remember {
                { velocityY ->
                    val shouldOpen = velocityY < -420f || (velocityY <= 420f && drawerProgress.value > 0.24f)
                    stateHolder.setDrawerOpen(shouldOpen)
                    scope.launch {
                        try {
                            drawerProgress.animateTo(
                                targetValue = if (shouldOpen) 1f else 0f,
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 440f),
                            )
                        } finally {
                            isDraggingDrawer = false
                        }
                    }
                }
            }

            val searchProgressState = animateFloatAsState(
                targetValue = if (uiState.searchOpen) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
                label = "searchProgress",
            )
            val blurAllowed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (settings?.blurEnabled ?: true)
            // Defer Animatable reads with derivedStateOf so dragging never recomposes root/workspace per frame
            val drawerVisible by remember { derivedStateOf { drawerProgress.value > 0.004f } }
            val blurActive by remember(blurAllowed, crossWindowBlurSupported) {
                derivedStateOf {
                    blurAllowed && crossWindowBlurSupported &&
                        (drawerProgress.value > 0.01f || searchProgressState.value > 0.01f)
                }
            }

            LaunchedEffect(blurAllowed, crossWindowBlurSupported) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    snapshotFlow {
                        if (blurAllowed && crossWindowBlurSupported) {
                            (maxOf(drawerProgress.value, searchProgressState.value) * 76f).toInt().coerceIn(0, 76)
                        } else {
                            0
                        }
                    }
                        .distinctUntilChanged()
                        .collect { radiusPx ->
                            val attrs = window.attributes
                            val wantsFlag = radiusPx > 0
                            val hasFlag = (attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
                            if (wantsFlag != hasFlag || attrs.blurBehindRadius != radiusPx) {
                                if (wantsFlag) {
                                    attrs.flags = attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                                } else {
                                    attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                                }
                                attrs.blurBehindRadius = radiusPx
                                window.attributes = attrs
                            }
                        }
                }
            }

            CompositionLocalProvider(
                LocalIconStyle provides iconStyle,
                LocalMotionProfile provides motionProfile,
                LocalLauncherDensity provides densitySpec,
                LocalExtendedFeatureProvider provides container.extendedFeatures,
                LocalNotificationBadgeState provides NotificationBadgeState(
                    showNumbers = uiState.notificationBadgeMode == NotificationBadgeMode.Count,
                    countsByPackage = activeNotifCounts,
                ),
            ) {
                LauncherTheme(
                    themeMode = settings?.themeMode ?: ThemeMode.System,
                    useDynamicColor = settings?.useDynamicColor ?: true,
                    accentPalette = uiState.accentPalette,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (uiState.ready) {
                            WorkspaceScreen(
                                uiState = uiState,
                                stateHolder = stateHolder,
                                iconCache = container.iconCache,
                                appsManager = container.appsManager,
                                widgetHost = container.widgetHost,
                                torchController = container.torchController,
                                activeNotifPackages = activeNotifPackages,
                                activeNotifCounts = activeNotifCounts,
                                externalDragRootPos = liveDrawerDragRootPos,
                                externalDragActive = liveDrawerDragApp != null,
                                onGridBoundsChanged = { workspaceGridBounds = it },
                                onRequestDefaultHome = {
                                    roleLauncher.launch(container.appsManager.createDefaultHomeIntent())
                                },
                                onDrawerPullDelta = onDrawerPullDelta,
                                onDrawerPullSettle = onDrawerPullSettle,
                                modifier = Modifier.graphicsLayer {
                                    val p = if (liveDrawerDragApp != null) 0f else maxOf(drawerProgress.value, searchProgressState.value)
                                    val sc = 1f - 0.06f * p
                                    scaleX = sc
                                    scaleY = sc
                                    alpha = 1f - 0.25f * p
                                    renderEffect = if (blurAllowed && p > 0.02f) {
                                        val r = p * 34f
                                        BlurEffect(
                                            renderEffect = null,
                                            radiusX = r,
                                            radiusY = r,
                                            edgeTreatment = TileMode.Clamp,
                                        )
                                    } else {
                                        null
                                    }
                                },
                            )
                        }

                        if (uiState.drawerOpen || drawerVisible || liveDrawerDragApp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (liveDrawerDragApp != null) {
                                            // Keep pointer stream host alive while visually hiding the drawer immediately.
                                            alpha = 0f
                                            translationY = size.height * 0.85f
                                        } else {
                                            val p = drawerProgress.value.coerceIn(0f, 1f)
                                            translationY = (1f - p) * size.height * 0.85f
                                            alpha = (p * 1.45f).coerceIn(0f, 1f)
                                        }
                                    },
                            ) {
                                AppDrawerSheet(
                                    uiState = uiState,
                                    stateHolder = stateHolder,
                                    iconCache = container.iconCache,
                                    appsManager = container.appsManager,
                                    blurActive = blurActive,
                                    activeNotifPackages = activeNotifPackages,
                                    drawerProgressProvider = { drawerProgress.value },
                                    onPullDelta = onDrawerPullDelta,
                                    onPullSettle = onDrawerPullSettle,
                                    isLiveDragging = liveDrawerDragApp != null,
                                    onLiveDragStart = { entry, rootPt ->
                                        liveDrawerDragApp = entry
                                        liveDrawerDragRootPos = rootPt
                                        stateHolder.setDrawerOpen(false)
                                        scope.launch { drawerProgress.snapTo(0f) }
                                    },
                                    onLiveDragMove = { rootPt ->
                                        liveDrawerDragRootPos = rootPt
                                    },
                                    onLiveDragEnd = {
                                        val dragEntry = liveDrawerDragApp
                                        val dropPt = liveDrawerDragRootPos
                                        liveDrawerDragApp = null
                                        liveDrawerDragRootPos = null
                                        val gridCfg = uiState.state?.grid
                                        if (dragEntry != null && dropPt != null && gridCfg != null) {
                                            val (cell, _) = hitTestExternalDragCell(
                                                rootPos = dropPt,
                                                gridBounds = workspaceGridBounds,
                                                cols = gridCfg.columns.toInt(),
                                                rows = gridCfg.rows.toInt(),
                                                edgePx = with(density) { 28.dp.toPx() },
                                            )
                                            if (cell != null) {
                                                val targetPos = GridPos(
                                                    page = stateHolder.getCurrentHomePage().toUShort(),
                                                    col = cell.first.toUByte(),
                                                    row = cell.second.toUByte(),
                                                )
                                                stateHolder.dropDrawerAppDirectly(dragEntry, targetPos)
                                            }
                                        }
                                    },
                                    onLiveDragCancel = {
                                        liveDrawerDragApp = null
                                        liveDrawerDragRootPos = null
                                    },
                                )
                            }
                        }

                        val floatingApp = liveDrawerDragApp
                        val floatingPos = liveDrawerDragRootPos
                        if (floatingApp != null && floatingPos != null) {
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        translationX = floatingPos.x - size.width * 0.5f
                                        translationY = floatingPos.y - size.height * 0.5f
                                        scaleX = 1.12f
                                        scaleY = 1.12f
                                        shadowElevation = 18f
                                    },
                            ) {
                                AppIconTile(
                                    entry = floatingApp,
                                    iconCache = container.iconCache,
                                    appsManager = container.appsManager,
                                    showLabel = false,
                                    interactive = false,
                                    onClick = {},
                                    onLongClick = {},
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = uiState.searchOpen,
                            enter = fadeIn(animationSpec = tween(160)) +
                                slideInVertically(
                                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
                                ) { it / 6 },
                            exit = fadeOut(animationSpec = tween(120)) +
                                slideOutVertically(animationSpec = tween(140)) { it / 6 },
                        ) {
                            SearchOverlay(
                                uiState = uiState,
                                stateHolder = stateHolder,
                                iconCache = container.iconCache,
                                appsManager = container.appsManager,
                                blurActive = blurActive,
                            )
                        }

                        if (uiState.settingsOpen) {
                            SettingsScreen(
                                uiState = uiState,
                                stateHolder = stateHolder,
                                onClose = { stateHolder.setSettingsOpen(false) },
                                onExportBackup = { exportBackupLauncher.launch("hafif-launcher-backup.lcfg") },
                                onImportBackup = { importBackupLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                            )
                        }

                        uiState.pendingPinRequest?.let { pinReq ->
                            if (pinReq.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                                val info = pinReq.shortcutInfo
                                val label = info?.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                                    ?: info?.longLabel?.toString()
                                    ?: info?.id.orEmpty()
                                AlertDialog(
                                    onDismissRequest = stateHolder::dismissPinRequest,
                                    title = { Text(stringResource(R.string.pin_shortcut_title)) },
                                    text = { Text(label) },
                                    confirmButton = {
                                        TextButton(onClick = stateHolder::confirmPendingPinShortcut) {
                                            Text(stringResource(R.string.menu_add_home))
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = stateHolder::dismissPinRequest) {
                                            Text(stringResource(R.string.cancel))
                                        }
                                    },
                                )
                            } else if (pinReq.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET) {
                                val info = pinReq.getAppWidgetProviderInfo(this@MainActivity)
                                val label = info?.loadLabel(packageManager).orEmpty().ifBlank { info?.provider?.packageName.orEmpty() }
                                AlertDialog(
                                    onDismissRequest = stateHolder::dismissPinRequest,
                                    title = { Text(stringResource(R.string.pin_widget_title)) },
                                    text = { Text(label) },
                                    confirmButton = {
                                        TextButton(
                                            onClick = {
                                                stateHolder.dismissPinRequest()
                                                if (info == null || !pinReq.isValid) {
                                                    stateHolder.showWidgetLaunchFailed()
                                                    return@TextButton
                                                }
                                                val grid = uiState.state?.grid
                                                val cols = (grid?.columns?.toInt() ?: 4).coerceAtLeast(1)
                                                val rows = (grid?.rows?.toInt() ?: 5).coerceAtLeast(1)
                                                val (spanX, spanY) = container.widgetHost.computeSpanForProvider(
                                                    info = info,
                                                    gridCols = cols,
                                                    gridRows = rows,
                                                    cellWidthDp = uiState.workspaceCellWidthDp,
                                                    cellHeightDp = uiState.workspaceCellHeightDp,
                                                )
                                                val option = WidgetProviderOption(info, info.provider.packageName, label, spanX, spanY)
                                                val widgetId = container.widgetHost.allocateWidgetId()
                                                if (container.widgetHost.tryBindWidget(widgetId, info.provider)) {
                                                    val extras = Bundle().apply {
                                                        putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                                                    }
                                                    if (!runCatching { pinReq.accept(extras) }.getOrDefault(false)) {
                                                        container.widgetHost.deleteWidgetId(widgetId)
                                                        stateHolder.showBindDenied()
                                                        return@TextButton
                                                    }
                                                    val cfgIntent = container.widgetHost.createConfigureIntent(widgetId, info)
                                                    if (cfgIntent != null) {
                                                        pendingWidget = PendingWidget(widgetId, option)
                                                        runCatching { configureWidgetLauncher.launch(cfgIntent) }.onFailure {
                                                            pendingWidget = null
                                                            container.widgetHost.deleteWidgetId(widgetId)
                                                            stateHolder.showWidgetLaunchFailed()
                                                        }
                                                    } else {
                                                        stateHolder.placeBoundWidget(widgetId, info.provider, spanX, spanY)
                                                    }
                                                } else {
                                                    pendingWidget = PendingWidget(widgetId, option, pinRequest = pinReq)
                                                    runCatching {
                                                        bindWidgetLauncher.launch(
                                                            container.widgetHost.createBindIntent(widgetId, info.provider),
                                                        )
                                                    }.onFailure {
                                                        pendingWidget = null
                                                        container.widgetHost.deleteWidgetId(widgetId)
                                                        stateHolder.showWidgetLaunchFailed()
                                                    }
                                                }
                                            },
                                        ) {
                                            Text(stringResource(R.string.menu_add_home))
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = stateHolder::dismissPinRequest) {
                                            Text(stringResource(R.string.cancel))
                                        }
                                    },
                                )
                            }
                        }

                        uiState.shortcutRemoveTarget?.let { (_, ref) ->
                            AlertDialog(
                                onDismissRequest = stateHolder::dismissRemoveShortcut,
                                title = { Text(stringResource(R.string.shortcut_remove_title)) },
                                text = { Text(ref.label) },
                                confirmButton = {
                                    TextButton(onClick = stateHolder::confirmRemoveShortcut) {
                                        Text(stringResource(R.string.widget_remove), color = MaterialTheme.colorScheme.error)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = stateHolder::dismissRemoveShortcut) {
                                        Text(stringResource(R.string.cancel))
                                    }
                                },
                            )
                        }

                        if (uiState.widgetPickerOpen) {
                            WidgetPickerDialog(
                                widgets = uiState.installedWidgets,
                                onDismiss = {
                                    stateHolder.clearStackTarget()
                                    stateHolder.closeWidgetPicker()
                                },
                                onSelectBuiltin = { kind, style ->
                                    stateHolder.clearStackTarget()
                                    stateHolder.placeBuiltinWidget(kind, style)
                                },
                                onSelect = { option ->
                                    stateHolder.closeWidgetPicker()
                                    val widgetId = container.widgetHost.allocateWidgetId()
                                    val pending = PendingWidget(widgetId, option)
                                    pendingWidget = pending
                                    if (container.widgetHost.tryBindWidget(widgetId, option.info.provider)) {
                                        val cfgIntent = container.widgetHost.createConfigureIntent(widgetId, option.info)
                                        if (cfgIntent != null) {
                                            runCatching { configureWidgetLauncher.launch(cfgIntent) }.onFailure {
                                                pendingWidget = null
                                                container.widgetHost.deleteWidgetId(widgetId)
                                                stateHolder.showWidgetLaunchFailed()
                                            }
                                        } else {
                                            pendingWidget = null
                                            val stackTarget = uiState.stackTargetHomeItemId
                                            if (stackTarget != null) {
                                                stateHolder.addWidgetToStack(stackTarget, widgetId, option.info.provider)
                                            } else {
                                                stateHolder.placeBoundWidget(
                                                    widgetId,
                                                    option.info.provider,
                                                    option.spanX,
                                                    option.spanY,
                                                )
                                            }
                                        }
                                    } else {
                                        runCatching {
                                            bindWidgetLauncher.launch(
                                                container.widgetHost.createBindIntent(widgetId, option.info.provider),
                                            )
                                        }.onFailure {
                                            pendingWidget = null
                                            container.widgetHost.deleteWidgetId(widgetId)
                                            stateHolder.showWidgetLaunchFailed()
                                        }
                                    }
                                },
                            )
                        }

                        val menuTarget = uiState.contextMenuTarget
                        if (menuTarget != null) {
                            QuickMenuDialog(
                                target = menuTarget,
                                shortcuts = uiState.contextMenuShortcuts,
                                appsByKey = uiState.appsByKey,
                                swipeUpMap = uiState.swipeUpMap,
                                stateHolder = stateHolder,
                            )
                        }

                        val renameTarget = uiState.renameTarget
                        if (renameTarget != null) {
                            RenameDialog(
                                target = renameTarget,
                                onDismiss = stateHolder::dismissRenameDialog,
                                onSubmit = { text -> stateHolder.submitRename(renameTarget, text) },
                            )
                        }

                        val swipeUpSource = uiState.swipeUpPickerSource
                        if (swipeUpSource != null) {
                            SwipeUpAppPickerDialog(
                                source = swipeUpSource,
                                apps = uiState.drawerApps,
                                hasExisting = swipeUpSource.key.stableId in uiState.swipeUpMap,
                                onDismiss = stateHolder::dismissSwipeUpPicker,
                                onSelect = { target -> stateHolder.setSwipeUpTarget(swipeUpSource, target) },
                            )
                        }

                        val statusMsg = uiState.statusMessage
                        if (statusMsg != null) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 84.dp),
                            ) {
                                Text(
                                    text = statusMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                container.iconCache.trimAll()
            } else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                container.iconCache.trimToHalf()
            }
        }
    }

    @Deprecated("Android sistem düşük bellek geri çağrısı")
    override fun onLowMemory() {
        super.onLowMemory()
        if (::container.isInitialized) {
            container.iconCache.trimAll()
        }
    }

    override fun onDestroy() {
        if (::container.isInitialized) {
            container.extendedFeatures.shutdown()
        }
        if (::stateHolder.isInitialized) {
            stateHolder.destroy()
        }
        super.onDestroy()
    }
}
