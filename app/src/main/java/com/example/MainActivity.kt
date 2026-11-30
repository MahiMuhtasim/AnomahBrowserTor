package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.BrowserDialogRequest
import com.example.browser.TabUiState
import com.example.data.local.ShortcutEntity
import com.example.ui.BrowserViewModel
import com.example.ui.components.BrowserBottomNavBar
import com.example.ui.components.BrowserTopOmnibox
import com.example.ui.components.GeckoViewViewport
import com.example.ui.components.NewTabHome
import com.example.ui.components.TorConnectionGate
import com.example.ui.settings.SettingsFlowScreen
import com.example.ui.sheets.BookmarksSheet
import com.example.ui.sheets.CircuitPathSheet
import com.example.ui.sheets.ClearSessionConfirmDialog
import com.example.ui.sheets.DownloadsSheet
import com.example.ui.sheets.NewIdentityConfirmDialog
import com.example.ui.sheets.ShortcutEditorDialog
import com.example.ui.sheets.TabSwitcherSheet
import com.example.ui.theme.AnomahTorTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()

            AnomahTorTheme(selectedTheme = preferences.theme) {
                AnomahTorRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataUri = intent?.dataString ?: return
        if (intent.action == Intent.ACTION_VIEW && (dataUri.startsWith("http://") || dataUri.startsWith("https://"))) {
            viewModel.navigateToInput(dataUri)
        }
    }
}

@Composable
private fun AnomahTorRoot(viewModel: BrowserViewModel) {
    val context = LocalContext.current
    val torState by viewModel.torState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val isBookmarked by viewModel.isCurrentUrlBookmarked.collectAsStateWithLifecycle()
    val totalTrackersBlocked by viewModel.totalTrackersBlocked.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val showConnectionGate by viewModel.showConnectionGate.collectAsStateWithLifecycle()
    val findInPageVisible by viewModel.findInPageVisible.collectAsStateWithLifecycle()
    val findQuery by viewModel.findQuery.collectAsStateWithLifecycle()
    val activeDialog by viewModel.activeDialog.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Modal sheet & dialog visibility state
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showCircuitSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showNewIdentityDialog by remember { mutableStateOf(false) }
    var showClearSessionDialog by remember { mutableStateOf(false) }
    var showSettingsFlow by remember { mutableStateOf(false) }
    var startSettingsOnBridges by remember { mutableStateOf(false) }
    var shortcutDialogOpen by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    // Notification runtime permission on Android 13+
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        viewModel.onActivityReady()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Pending Android runtime permissions callback from GeckoView PermissionDelegate
    var pendingPermResultCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val runtimePermsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        pendingPermResultCallback?.invoke(allGranted)
        pendingPermResultCallback = null
    }

    // Zero-permission SAF document picker for GeckoView <input type="file">
    var pendingFileUploadCallback by remember { mutableStateOf<((Array<Uri>?) -> Unit)?>(null) }
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingFileUploadCallback?.invoke(if (uri != null) arrayOf(uri) else null)
        pendingFileUploadCallback = null
    }

    LaunchedEffect(activeDialog) {
        if (activeDialog is BrowserDialogRequest.FileUpload) {
            val req = activeDialog as BrowserDialogRequest.FileUpload
            pendingFileUploadCallback = req.onFileSelected
            viewModel.dismissDialog()
            filePickerLauncher.launch(arrayOf("*/*"))
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    val currentTab = activeTab ?: TabUiState(isHome = true)

    // System back button handling for active web tab
    BackHandler(enabled = !currentTab.isHome && !showSettingsFlow && !showConnectionGate) {
        viewModel.goBack()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!currentTab.isFullscreen) {
                    BrowserTopOmnibox(
                        tab = currentTab,
                        torState = torState,
                        shieldEnabled = preferences.shieldEnabled,
                        findInPageVisible = findInPageVisible,
                        findQuery = findQuery,
                        onUrlSubmit = { viewModel.navigateToInput(it) },
                        onReloadStop = { viewModel.reloadOrStop() },
                        onSecurityBadgeClick = { showCircuitSheet = true },
                        onShieldBadgeClick = {
                            viewModel.setShieldEnabled(!preferences.shieldEnabled)
                        },
                        onFindQueryChange = { viewModel.updateFindQuery(it) },
                        onFindNext = { viewModel.findNext(it) },
                        onFindClose = { viewModel.toggleFindInPage() }
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (currentTab.isHome) {
                        NewTabHome(
                            torState = torState,
                            preferences = preferences,
                            shortcuts = shortcuts,
                            totalTrackersBlocked = totalTrackersBlocked,
                            onSearchSubmit = { viewModel.navigateToInput(it) },
                            onSelectSearchEngine = { viewModel.setSearchEngine(it) },
                            onShortcutClick = { viewModel.navigateToInput(it.url) },
                            onShortcutLongPress = { shortcut ->
                                editingShortcut = shortcut
                                shortcutDialogOpen = true
                            },
                            onAddShortcutClick = {
                                editingShortcut = null
                                shortcutDialogOpen = true
                            },
                            onCircuitPillClick = {
                                if (torState.isConnected) {
                                    viewModel.refreshCircuitInfo()
                                    showCircuitSheet = true
                                } else {
                                    viewModel.openConnectionGate()
                                }
                            },
                            onShieldPillClick = {
                                viewModel.setShieldEnabled(!preferences.shieldEnabled)
                            }
                        )
                    } else {
                        val controller = viewModel.getActiveTabController()
                        GeckoViewViewport(session = controller?.session)
                    }
                }

                if (!currentTab.isFullscreen) {
                    BrowserBottomNavBar(
                        tab = currentTab,
                        tabCount = tabs.size,
                        isBookmarked = isBookmarked,
                        onBack = { viewModel.goBack() },
                        onForward = { viewModel.goForward() },
                        onHome = { viewModel.goHome() },
                        onTabsClick = { showTabSwitcher = true },
                        onNewIdentityClick = { showNewIdentityDialog = true },
                        onNewTab = { viewModel.createNewTab(select = true) },
                        onToggleDesktop = { viewModel.toggleDesktopMode() },
                        onFindInPage = { viewModel.toggleFindInPage() },
                        onShareUrl = {
                            if (currentTab.url.isNotBlank()) {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, currentTab.url)
                                }
                                context.startActivity(Intent.createChooser(share, "Share link"))
                            }
                        },
                        onToggleBookmark = { viewModel.toggleCurrentBookmark() },
                        onOpenBookmarks = { showBookmarksSheet = true },
                        onOpenDownloads = { showDownloadsSheet = true },
                        onOpenCircuitInfo = {
                            viewModel.refreshCircuitInfo()
                            showCircuitSheet = true
                        },
                        onOpenConnectionGate = { viewModel.openConnectionGate() },
                        onOpenSettings = {
                            startSettingsOnBridges = false
                            showSettingsFlow = true
                        }
                    )
                }
            }
        }

        // Tor Bootstrap / Connection Gate Overlay
        AnimatedVisibility(
            visible = showConnectionGate && !showSettingsFlow,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            TorConnectionGate(
                torState = torState,
                wallpaper = preferences.wallpaper,
                onConnectClick = { viewModel.connectTor() },
                onDisconnectClick = { viewModel.disconnectTor() },
                onConfigureBridgesClick = {
                    startSettingsOnBridges = true
                    showSettingsFlow = true
                },
                onExploreUiClick = { viewModel.dismissConnectionGateToBrowseUi() }
            )
        }

        // Organized Settings Screen (Navigation Compose)
        AnimatedVisibility(
            visible = showSettingsFlow,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            SettingsFlowScreen(
                torState = torState,
                preferences = preferences,
                totalTrackersBlocked = totalTrackersBlocked,
                initialStartOnBridges = startSettingsOnBridges,
                onCloseSettings = { showSettingsFlow = false },
                onConnectTor = { viewModel.connectTor() },
                onDisconnectTor = { viewModel.disconnectTor() },
                onOpenCircuitSheet = {
                    viewModel.refreshCircuitInfo()
                    showCircuitSheet = true
                },
                onRequestClearSession = { showClearSessionDialog = true },
                onSetBridgeConfig = { mode, lines -> viewModel.setBridgeConfig(mode, lines) },
                onSetSecurityLevel = { viewModel.setSecurityLevel(it) },
                onSetShieldEnabled = { viewModel.setShieldEnabled(it) },
                onSetHttpsOnly = { viewModel.setHttpsOnlyMode(it) },
                onSetAntiFingerprinting = { viewModel.setAntiFingerprinting(it) },
                onSetWebRtcDisabled = { viewModel.setWebRtcDisabled(it) },
                onSetSearchEngine = { viewModel.setSearchEngine(it) },
                onSetTheme = { viewModel.setTheme(it) },
                onSetWallpaper = { viewModel.setWallpaper(it) },
                onSetDesktopDefault = { viewModel.setDesktopSiteDefault(it) },
                onSetBackgroundMedia = { viewModel.setBackgroundMediaControls(it) },
                onSetAutoConnectTor = { viewModel.setAutoConnectTor(it) }
            )
        }
    }

    // Modal Bottom Sheets
    if (showTabSwitcher) {
        TabSwitcherSheet(
            tabs = tabs,
            activeTabId = activeTabId,
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onNewTab = { viewModel.createNewTab(select = true) },
            onBurnAllTabs = { viewModel.closeAllTabs() },
            onDismiss = { showTabSwitcher = false }
        )
    }

    if (showCircuitSheet) {
        CircuitPathSheet(
            torState = torState,
            onRefreshCircuit = { viewModel.refreshCircuitInfo() },
            onNewIdentity = { viewModel.performNewIdentity() },
            onOpenSettings = {
                startSettingsOnBridges = true
                showSettingsFlow = true
            },
            onDismiss = { showCircuitSheet = false }
        )
    }

    if (showBookmarksSheet) {
        BookmarksSheet(
            bookmarks = bookmarks,
            onOpenUrl = { viewModel.navigateToInput(it) },
            onDeleteBookmark = { viewModel.deleteBookmark(it) },
            onDismiss = { showBookmarksSheet = false }
        )
    }

    if (showDownloadsSheet) {
        DownloadsSheet(
            downloads = downloads,
            onDismiss = { showDownloadsSheet = false }
        )
    }

    // Dialogs
    if (shortcutDialogOpen) {
        val currentShortcut = editingShortcut
        ShortcutEditorDialog(
            editingShortcut = currentShortcut,
            onSave = { title, url ->
                if (currentShortcut == null) {
                    viewModel.addShortcut(title, url)
                } else {
                    viewModel.updateShortcut(currentShortcut.copy(title = title, url = url))
                }
            },
            onDelete = if (currentShortcut != null) {
                { viewModel.deleteShortcut(currentShortcut.id) }
            } else null,
            onDismiss = { shortcutDialogOpen = false }
        )
    }

    if (showNewIdentityDialog) {
        NewIdentityConfirmDialog(
            onConfirm = { viewModel.performNewIdentity() },
            onDismiss = { showNewIdentityDialog = false }
        )
    }

    if (showClearSessionDialog) {
        ClearSessionConfirmDialog(
            onConfirm = { viewModel.clearSessionDataOnly() },
            onDismiss = { showClearSessionDialog = false }
        )
    }

    when (val dlg = activeDialog) {
        is BrowserDialogRequest.JsAlert -> {
            AlertDialog(
                onDismissRequest = {
                    dlg.onDismiss()
                    viewModel.dismissDialog()
                },
                title = { Text(dlg.title) },
                text = { Text(dlg.message) },
                confirmButton = {
                    Button(onClick = {
                        dlg.onDismiss()
                        viewModel.dismissDialog()
                    }) {
                        Text("OK")
                    }
                }
            )
        }
        is BrowserDialogRequest.JsConfirm -> {
            AlertDialog(
                onDismissRequest = {
                    dlg.onConfirm(false)
                    viewModel.dismissDialog()
                },
                title = { Text(dlg.title) },
                text = { Text(dlg.message) },
                dismissButton = {
                    TextButton(onClick = {
                        dlg.onConfirm(false)
                        viewModel.dismissDialog()
                    }) {
                        Text("Cancel")
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        dlg.onConfirm(true)
                        viewModel.dismissDialog()
                    }) {
                        Text("Allow")
                    }
                }
            )
        }
        is BrowserDialogRequest.SitePermission -> {
            AlertDialog(
                onDismissRequest = {
                    dlg.onResult(false)
                    viewModel.dismissDialog()
                },
                title = { Text("Permission Request") },
                text = {
                    Text("Allow ${dlg.origin} to access ${dlg.permissionLabel}?")
                },
                dismissButton = {
                    TextButton(onClick = {
                        dlg.onResult(false)
                        viewModel.dismissDialog()
                    }) {
                        Text("Deny")
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val missingPerms = dlg.androidPermissions.filter { perm ->
                            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
                        }
                        if (missingPerms.isNotEmpty()) {
                            pendingPermResultCallback = dlg.onResult
                            viewModel.dismissDialog()
                            runtimePermsLauncher.launch(missingPerms.toTypedArray())
                        } else {
                            dlg.onResult(true)
                            viewModel.dismissDialog()
                        }
                    }) {
                        Text("Allow")
                    }
                }
            )
        }
        is BrowserDialogRequest.FileUpload -> Unit
        null -> Unit
    }
}
