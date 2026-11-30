package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.util.Log
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AnomahApplication
import com.example.browser.BrowserDialogRequest
import com.example.browser.BrowserTabController
import com.example.browser.DownloadRecord
import com.example.browser.TabEventCallbacks
import com.example.browser.TabUiState
import com.example.data.local.BookmarkEntity
import com.example.data.local.ShortcutEntity
import com.example.data.prefs.AnomahTheme
import com.example.data.prefs.BridgeMode
import com.example.data.prefs.NewTabWallpaper
import com.example.data.prefs.SearchEngine
import com.example.data.prefs.SecurityLevel
import com.example.data.prefs.UserPreferences
import com.example.media.AnomahMediaService
import com.example.tor.TorConnectionState
import com.example.tor.TorState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.MediaSession
import java.net.URLEncoder

class BrowserViewModel(application: Application) : AndroidViewModel(application), TabEventCallbacks {

    companion object {
        private const val TAG = "AnomahBrowserVM"
    }

    private val app = application as AnomahApplication
    private val torManager = app.torManager
    private val geckoEngine = app.geckoEngineManager
    private val libraryRepo = app.libraryRepository
    private val prefsRepo = app.preferencesRepository

    val torState: StateFlow<TorState> = torManager.torState

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPreferences()
    )

    val bookmarks: StateFlow<List<BookmarkEntity>> = libraryRepo.bookmarks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val shortcuts: StateFlow<List<ShortcutEntity>> = libraryRepo.shortcuts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val totalTrackersBlocked: StateFlow<Int> = geckoEngine.totalTrackersBlocked
    val downloads: StateFlow<List<DownloadRecord>> = geckoEngine.downloads

    private val tabControllers = linkedMapOf<String, BrowserTabController>()

    private val initialTab = TabUiState(isHome = true)
    private val _tabs = MutableStateFlow(listOf(initialTab))
    val tabs: StateFlow<List<TabUiState>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(initialTab.id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<TabUiState?> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, initialTab)

    val isCurrentUrlBookmarked: StateFlow<Boolean> = combine(activeTab, bookmarks) { tab, list ->
        val url = tab?.url ?: ""
        url.isNotBlank() && list.any { it.url == url }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _activeDialog = MutableStateFlow<BrowserDialogRequest?>(null)
    val activeDialog: StateFlow<BrowserDialogRequest?> = _activeDialog.asStateFlow()

    private val _showConnectionGate = MutableStateFlow(true)
    val showConnectionGate: StateFlow<Boolean> = _showConnectionGate.asStateFlow()

    private val _findInPageVisible = MutableStateFlow(false)
    val findInPageVisible: StateFlow<Boolean> = _findInPageVisible.asStateFlow()

    private val _findQuery = MutableStateFlow("")
    val findQuery: StateFlow<String> = _findQuery.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var pendingNavigationUrl: String? = null
    private var autoConnectTriggered = false
    private var mediaService: AnomahMediaService? = null
    private var mediaBound = false

    private val mediaConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? AnomahMediaService.LocalBinder ?: return
            mediaService = binder.getService()
            mediaBound = true
            mediaService?.setCallbacks(object : AnomahMediaService.MediaControlCallbacks {
                override fun onMediaPlay() {
                    getActiveTabController()?.activeMediaSession?.play()
                }

                override fun onMediaPause() {
                    getActiveTabController()?.activeMediaSession?.pause()
                }

                override fun onMediaStop() {
                    getActiveTabController()?.activeMediaSession?.stop()
                }
            })
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            mediaService = null
            mediaBound = false
        }
    }

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collectLatest { prefs ->
                torManager.updateBridgePreferences(prefs.bridgeMode, prefs.customBridgeLines)
                val ts = torState.value
                geckoEngine.applyRuntimePreferences(prefs, ts.socksHost, ts.socksPort)
                tabControllers.values.forEach { controller ->
                    val ui = _tabs.value.firstOrNull { it.id == controller.id }
                    controller.applySettings(prefs, ui?.isDesktopMode ?: prefs.desktopSiteDefault)
                }
            }
        }

        viewModelScope.launch {
            torState.collectLatest { state ->
                if (state.isConnected) {
                    geckoEngine.applyRuntimePreferences(preferences.value, state.socksHost, state.socksPort)
                    _showConnectionGate.value = false
                    pendingNavigationUrl?.let { queued ->
                        pendingNavigationUrl = null
                        navigateToInput(queued)
                    }
                }
            }
        }
    }

    fun onActivityReady() {
        if (autoConnectTriggered) return
        autoConnectTriggered = true
        viewModelScope.launch {
            kotlinx.coroutines.delay(150)
            val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrDefault(UserPreferences())
            if (prefs.autoConnectTor && torState.value.connectionState == TorConnectionState.DISCONNECTED) {
                torManager.startTor()
            }
        }
    }

    fun connectTor() {
        torManager.startTor()
    }

    fun disconnectTor() {
        pendingNavigationUrl = null
        torManager.stopTor()
        _showConnectionGate.value = true
    }

    fun openConnectionGate() {
        _showConnectionGate.value = true
    }

    fun dismissConnectionGateToBrowseUi() {
        _showConnectionGate.value = false
    }

    fun getActiveTabController(): BrowserTabController? {
        val id = _activeTabId.value
        return tabControllers[id]
    }

    private fun getOrCreateTabController(tabId: String): BrowserTabController? {
        tabControllers[tabId]?.let { return it }
        return try {
            val prefs = preferences.value
            val ts = torState.value
            val runtime = geckoEngine.getOrCreateRuntime(prefs, ts.socksHost, ts.socksPort)
            val tabUi = _tabs.value.firstOrNull { it.id == tabId }
            val desktop = tabUi?.isDesktopMode ?: prefs.desktopSiteDefault
            val controller = BrowserTabController(
                id = tabId,
                appContext = app,
                runtime = runtime,
                initialDesktopMode = desktop,
                securityLevel = prefs.securityLevel,
                shieldEnabled = prefs.shieldEnabled,
                callbacks = this
            )
            tabControllers[tabId] = controller
            controller
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize GeckoView tab controller", t)
            _snackbarMessage.value = "Browser engine error: ${t.localizedMessage ?: "Unable to start GeckoView"}"
            null
        }
    }

    fun createNewTab(initialUrl: String? = null, select: Boolean = true): String {
        val prefs = preferences.value
        val tabState = TabUiState(isDesktopMode = prefs.desktopSiteDefault, isHome = initialUrl == null)
        _tabs.update { it + tabState }
        if (select) {
            _activeTabId.value = tabState.id
        }
        if (!initialUrl.isNullOrBlank()) {
            val controller = getOrCreateTabController(tabState.id)
            if (controller != null) {
                loadUrlOnController(controller, initialUrl)
            }
        }
        return tabState.id
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        val removed = tabControllers.remove(tabId)
        removed?.close()
        val remaining = _tabs.value.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            val fresh = TabUiState(isDesktopMode = preferences.value.desktopSiteDefault, isHome = true)
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                _activeTabId.value = remaining.last().id
            }
        }
    }

    fun closeAllTabs() {
        tabControllers.values.forEach { it.close() }
        tabControllers.clear()
        val fresh = TabUiState(isDesktopMode = preferences.value.desktopSiteDefault, isHome = true)
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
    }

    fun navigateToInput(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        val resolvedUrl = resolveUrlOrSearch(trimmed, preferences.value.searchEngine)
        if (!torState.value.isConnected) {
            pendingNavigationUrl = resolvedUrl
            _showConnectionGate.value = true
            if (torState.value.connectionState == TorConnectionState.DISCONNECTED ||
                torState.value.connectionState == TorConnectionState.ERROR
            ) {
                torManager.startTor()
            }
            _snackbarMessage.value = "Waiting for Tor circuit before loading page…"
            return
        }

        val currentTabId = activeTab.value?.id ?: createNewTab(select = true)
        val controller = getOrCreateTabController(currentTabId) ?: return
        loadUrlOnController(controller, resolvedUrl)
    }

    private fun loadUrlOnController(controller: BrowserTabController, url: String) {
        _findInPageVisible.value = false
        _findQuery.value = ""
        controller.loadUri(url)
    }

    fun goHome() {
        val current = activeTab.value ?: return
        _findInPageVisible.value = false
        getActiveTabController()?.session?.stop()
        onTabStateChanged(current.id) {
            it.copy(isHome = true, isLoading = false, title = "New Tab")
        }
    }

    fun goBack(): Boolean {
        val current = activeTab.value ?: return false
        if (current.isFullscreen) {
            getActiveTabController()?.session?.exitFullScreen()
            return true
        }
        if (!current.isHome && current.canGoBack) {
            getActiveTabController()?.session?.goBack()
            return true
        }
        if (!current.isHome) {
            goHome()
            return true
        }
        return false
    }

    fun goForward() {
        val current = activeTab.value ?: return
        if (!current.isHome && current.canGoForward) {
            getActiveTabController()?.session?.goForward()
        }
    }

    fun reloadOrStop() {
        val current = activeTab.value ?: return
        if (current.isHome) return
        val controller = getOrCreateTabController(current.id) ?: return
        if (current.isLoading) {
            controller.session.stop()
        } else {
            if (!torState.value.isConnected) {
                _showConnectionGate.value = true
                return
            }
            controller.session.reload()
        }
    }

    fun toggleDesktopMode() {
        val current = activeTab.value ?: return
        val nextDesktop = !current.isDesktopMode
        onTabStateChanged(current.id) { it.copy(isDesktopMode = nextDesktop) }
        val controller = getActiveTabController() ?: return
        controller.applySettings(preferences.value, nextDesktop)
        if (!current.isHome) {
            controller.session.reload()
        }
    }

    fun toggleFindInPage() {
        val next = !_findInPageVisible.value
        _findInPageVisible.value = next
        if (!next) {
            _findQuery.value = ""
            getActiveTabController()?.session?.finder?.clear()
        }
    }

    fun updateFindQuery(query: String) {
        _findQuery.value = query
        val finder = getActiveTabController()?.session?.finder ?: return
        if (query.isBlank()) {
            finder.clear()
        } else {
            finder.find(query, 0)
        }
    }

    fun findNext(forward: Boolean) {
        val query = _findQuery.value
        if (query.isBlank()) return
        val flags = if (forward) 0 else GeckoSession.FINDER_FIND_BACKWARDS
        getActiveTabController()?.session?.finder?.find(query, flags)
    }

    fun performNewIdentity() {
        viewModelScope.launch {
            closeAllTabs()
            geckoEngine.clearAllBrowsingData()
            val rotated = torManager.requestNewIdentity()
            _snackbarMessage.value = if (rotated) {
                "New Tor Identity ready • Circuit & session wiped"
            } else {
                "Session wiped • Connect Tor to rotate circuit"
            }
        }
    }

    fun clearSessionDataOnly() {
        closeAllTabs()
        geckoEngine.clearAllBrowsingData {
            _snackbarMessage.value = "Session cookies, cache, and tabs cleared"
        }
    }

    fun refreshCircuitInfo() {
        viewModelScope.launch { torManager.refreshCircuitInfo() }
    }

    fun toggleCurrentBookmark() {
        val tab = activeTab.value ?: return
        if (tab.isHome || tab.url.isBlank()) return
        val bookmarked = isCurrentUrlBookmarked.value
        viewModelScope.launch {
            libraryRepo.toggleBookmark(tab.title, tab.url, bookmarked)
            _snackbarMessage.value = if (bookmarked) "Removed from Bookmarks" else "Saved to Bookmarks"
        }
    }

    fun deleteBookmark(id: Int) {
        viewModelScope.launch { libraryRepo.deleteBookmark(id) }
    }

    fun addShortcut(title: String, url: String) {
        viewModelScope.launch { libraryRepo.addShortcut(title, url) }
    }

    fun updateShortcut(shortcut: ShortcutEntity) {
        viewModelScope.launch { libraryRepo.updateShortcut(shortcut) }
    }

    fun deleteShortcut(id: Int) {
        viewModelScope.launch { libraryRepo.deleteShortcut(id) }
    }

    // Settings mutations
    fun setTheme(theme: AnomahTheme) = viewModelScope.launch { prefsRepo.setTheme(theme) }
    fun setWallpaper(wallpaper: NewTabWallpaper) = viewModelScope.launch { prefsRepo.setWallpaper(wallpaper) }
    fun setSearchEngine(engine: SearchEngine) = viewModelScope.launch { prefsRepo.setSearchEngine(engine) }
    fun setSecurityLevel(level: SecurityLevel) = viewModelScope.launch { prefsRepo.setSecurityLevel(level) }
    fun setBridgeConfig(mode: BridgeMode, customLines: String) =
        viewModelScope.launch { prefsRepo.setBridgeConfig(mode, customLines) }
    fun setShieldEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShieldEnabled(enabled) }
    fun setHttpsOnlyMode(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHttpsOnlyMode(enabled) }
    fun setAntiFingerprinting(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAntiFingerprinting(enabled) }
    fun setWebRtcDisabled(disabled: Boolean) = viewModelScope.launch { prefsRepo.setWebRtcDisabled(disabled) }
    fun setDesktopSiteDefault(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDesktopSiteDefault(enabled) }
    fun setBackgroundMediaControls(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setBackgroundMediaControls(enabled)
        if (!enabled) {
            mediaService?.stopMediaSession()
        }
    }
    fun setAutoConnectTor(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoConnectTor(enabled) }

    fun dismissDialog() {
        _activeDialog.value = null
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    private fun resolveUrlOrSearch(input: String, engine: SearchEngine): String {
        if (input.startsWith("http://", ignoreCase = true) ||
            input.startsWith("https://", ignoreCase = true) ||
            input.startsWith("about:", ignoreCase = true)
        ) {
            return input
        }
        val noSpaces = !input.contains(" ")
        val looksLikeOnion = noSpaces && input.contains(".onion", ignoreCase = true)
        val looksLikeDomain = noSpaces && (Patterns.WEB_URL.matcher(input).matches() || input.contains("."))
        return when {
            looksLikeOnion -> "http://$input"
            looksLikeDomain -> "https://$input"
            else -> {
                val encoded = URLEncoder.encode(input, "UTF-8")
                engine.searchUrlTemplate.replace("%s", encoded)
            }
        }
    }

    // TabEventCallbacks
    override fun isTorConnected(): Boolean = torState.value.isConnected

    override fun getPreferences(): UserPreferences = preferences.value

    override fun onTabStateChanged(tabId: String, updater: (TabUiState) -> TabUiState) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) updater(it) else it }
        }
    }

    override fun onBlockedTorNavigation(url: String) {
        pendingNavigationUrl = url
        _showConnectionGate.value = true
        _snackbarMessage.value = "Blocked leak: Waiting for Tor circuit"
    }

    override fun onDownloadRequested(url: String, fileName: String) {
        if (!torState.value.isConnected) {
            _snackbarMessage.value = "Connect Tor before downloading files"
            return
        }
        geckoEngine.downloadViaTor(url, fileName)
        _snackbarMessage.value = "Downloading over Tor: $fileName"
    }

    override fun onDialogRequested(request: BrowserDialogRequest) {
        _activeDialog.value = request
    }

    override fun onMediaActivated(tabId: String, session: MediaSession) {
        if (!preferences.value.backgroundMediaControls) return
        try {
            val intent = Intent(app, AnomahMediaService::class.java)
            if (!mediaBound) {
                app.bindService(intent, mediaConnection, Context.BIND_AUTO_CREATE)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to bind media service", e)
        }
    }

    override fun onMediaMetadata(tabId: String, title: String?, artist: String?, isPlaying: Boolean) {
        if (!preferences.value.backgroundMediaControls) return
        mediaService?.updateMediaState(title, artist, isPlaying)
    }

    override fun onMediaDeactivated(tabId: String) {
        mediaService?.stopMediaSession()
    }

    override fun onRequestOpenNewTab(url: String) {
        createNewTab(initialUrl = url, select = true)
    }

    override fun onCleared() {
        tabControllers.values.forEach { it.close() }
        tabControllers.clear()
        if (mediaBound) {
            runCatching { app.unbindService(mediaConnection) }
            mediaBound = false
        }
        super.onCleared()
    }
}
