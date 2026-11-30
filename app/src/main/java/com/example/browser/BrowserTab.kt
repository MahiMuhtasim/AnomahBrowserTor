package com.example.browser

import android.content.Context
import android.net.Uri
import android.webkit.URLUtil
import com.example.data.prefs.SecurityLevel
import com.example.data.prefs.UserPreferences
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebResponse
import java.util.UUID

data class TabUiState(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "",
    val isHome: Boolean = true,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecure: Boolean = false,
    val isOnion: Boolean = false,
    val isDesktopMode: Boolean = false,
    val blockedTrackersOnTab: Int = 0,
    val isFullscreen: Boolean = false,
    val securityHost: String = ""
)

sealed class BrowserDialogRequest {
    data class JsAlert(
        val title: String,
        val message: String,
        val onDismiss: () -> Unit
    ) : BrowserDialogRequest()

    data class JsConfirm(
        val title: String,
        val message: String,
        val onConfirm: (Boolean) -> Unit
    ) : BrowserDialogRequest()

    data class SitePermission(
        val origin: String,
        val permissionLabel: String,
        val androidPermissions: List<String>,
        val onResult: (Boolean) -> Unit
    ) : BrowserDialogRequest()

    data class FileUpload(
        val onFileSelected: (Array<Uri>?) -> Unit
    ) : BrowserDialogRequest()
}

interface TabEventCallbacks {
    fun isTorConnected(): Boolean
    fun getPreferences(): UserPreferences
    fun onTabStateChanged(tabId: String, updater: (TabUiState) -> TabUiState)
    fun onBlockedTorNavigation(url: String)
    fun onDownloadRequested(url: String, fileName: String)
    fun onDialogRequested(request: BrowserDialogRequest)
    fun onMediaActivated(tabId: String, session: MediaSession)
    fun onMediaMetadata(tabId: String, title: String?, artist: String?, isPlaying: Boolean)
    fun onMediaDeactivated(tabId: String)
    fun onRequestOpenNewTab(url: String)
}

class BrowserTabController(
    val id: String,
    private val appContext: Context,
    private val runtime: GeckoRuntime,
    initialDesktopMode: Boolean,
    securityLevel: SecurityLevel,
    shieldEnabled: Boolean,
    private val callbacks: TabEventCallbacks
) {
    val session: GeckoSession
    var activeMediaSession: MediaSession? = null
        private set
    private var mediaTitle: String? = null
    private var mediaArtist: String? = null
    private var mediaPlaying: Boolean = false

    init {
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(true)
            .useTrackingProtection(shieldEnabled)
            .allowJavascript(securityLevel != SecurityLevel.SAFEST)
            .userAgentMode(
                if (initialDesktopMode) {
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                }
            )
            .build()

        session = GeckoSession(settings)
        attachDelegates()
        session.open(runtime)
    }

    fun applySettings(prefs: UserPreferences, desktopMode: Boolean) {
        session.settings.allowJavascript = prefs.securityLevel != SecurityLevel.SAFEST
        session.settings.useTrackingProtection = prefs.shieldEnabled
        session.settings.userAgentMode = if (desktopMode) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
    }

    fun loadUri(rawUrl: String) {
        if (!callbacks.isTorConnected()) {
            callbacks.onBlockedTorNavigation(rawUrl)
            return
        }
        callbacks.onTabStateChanged(id) {
            it.copy(isHome = false, url = rawUrl, isLoading = true, blockedTrackersOnTab = 0)
        }
        session.loadUri(rawUrl)
    }

    fun close() {
        session.close()
    }

    private fun attachDelegates() {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val safeUrl = url ?: return
                if (safeUrl == "about:blank") return
                val uri = Uri.parse(safeUrl)
                val host = uri.host ?: safeUrl
                val isOnion = host.endsWith(".onion", ignoreCase = true)
                val isHttps = safeUrl.startsWith("https://", ignoreCase = true)
                callbacks.onTabStateChanged(id) {
                    it.copy(
                        url = safeUrl,
                        isHome = false,
                        isOnion = isOnion,
                        isSecure = isHttps || isOnion,
                        securityHost = host
                    )
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                callbacks.onTabStateChanged(id) { it.copy(canGoBack = canGoBack) }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                callbacks.onTabStateChanged(id) { it.copy(canGoForward = canGoForward) }
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val targetUri = request.uri
                if (targetUri.startsWith("about:") || targetUri.startsWith("data:")) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                if (!callbacks.isTorConnected()) {
                    callbacks.onBlockedTorNavigation(targetUri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val prefs = callbacks.getPreferences()
                val isHttp = targetUri.startsWith("http://", ignoreCase = true)
                val isOnion = Uri.parse(targetUri).host?.endsWith(".onion", ignoreCase = true) == true
                if (isHttp && !isOnion && (prefs.httpsOnlyMode || prefs.securityLevel != SecurityLevel.STANDARD)) {
                    val upgraded = "https://" + targetUri.removePrefix("http://")
                    session.loadUri(upgraded)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession> {
                callbacks.onRequestOpenNewTab(uri)
                return GeckoResult.fromValue(null)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (url == "about:blank") return
                callbacks.onTabStateChanged(id) {
                    it.copy(isLoading = true, progress = 10, url = url, isHome = false)
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                callbacks.onTabStateChanged(id) {
                    it.copy(isLoading = false, progress = if (success) 100 else 0)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                callbacks.onTabStateChanged(id) { it.copy(progress = progress) }
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                callbacks.onTabStateChanged(id) {
                    it.copy(isSecure = securityInfo.isSecure || it.isOnion)
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val safeTitle = title?.takeIf { it.isNotBlank() } ?: return
                callbacks.onTabStateChanged(id) { it.copy(title = safeTitle) }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                callbacks.onTabStateChanged(id) { it.copy(isFullscreen = fullScreen) }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val contentDisposition = response.headers["Content-Disposition"]
                val mime = response.headers["Content-Type"]
                val fileName = URLUtil.guessFileName(response.uri, contentDisposition, mime)
                callbacks.onDownloadRequested(response.uri, fileName)
            }
        }

        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(
                session: GeckoSession,
                event: ContentBlocking.BlockEvent
            ) {
                callbacks.onTabStateChanged(id) {
                    it.copy(blockedTrackersOnTab = it.blockedTrackersOnTab + 1)
                }
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val list = permissions?.toList().orEmpty()
                if (list.isEmpty()) {
                    callback.grant()
                    return
                }
                callbacks.onDialogRequested(
                    BrowserDialogRequest.SitePermission(
                        origin = "Browser Engine",
                        permissionLabel = "Device Hardware Access",
                        androidPermissions = list
                    ) { granted ->
                        if (granted) callback.grant() else callback.reject()
                    }
                )
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                val result = GeckoResult<Int>()
                val label = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "Approximate Location"
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notifications"
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> "Audible Media Autoplay"
                    else -> "Site Feature"
                }
                val androidPerms = if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION) {
                    listOf(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                } else emptyList()

                callbacks.onDialogRequested(
                    BrowserDialogRequest.SitePermission(
                        origin = perm.uri,
                        permissionLabel = label,
                        androidPermissions = androidPerms
                    ) { granted ->
                        result.complete(
                            if (granted) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                            else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                        )
                    }
                )
                return result
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val androidPerms = buildList {
                    if (!video.isNullOrEmpty()) add(android.Manifest.permission.CAMERA)
                    if (!audio.isNullOrEmpty()) add(android.Manifest.permission.RECORD_AUDIO)
                }
                val label = when {
                    !video.isNullOrEmpty() && !audio.isNullOrEmpty() -> "Camera & Microphone"
                    !video.isNullOrEmpty() -> "Camera"
                    else -> "Microphone"
                }
                callbacks.onDialogRequested(
                    BrowserDialogRequest.SitePermission(
                        origin = uri,
                        permissionLabel = label,
                        androidPermissions = androidPerms
                    ) { granted ->
                        if (granted) {
                            callback.grant(video?.firstOrNull(), audio?.firstOrNull())
                        } else {
                            callback.reject()
                        }
                    }
                )
            }
        }

        session.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                callbacks.onDialogRequested(
                    BrowserDialogRequest.JsAlert(
                        title = prompt.title ?: "Page Notice",
                        message = prompt.message ?: ""
                    ) {
                        result.complete(prompt.dismiss())
                    }
                )
                return result
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                callbacks.onDialogRequested(
                    BrowserDialogRequest.JsConfirm(
                        title = prompt.title ?: "Confirm Action",
                        message = prompt.message ?: ""
                    ) { accepted ->
                        result.complete(
                            if (accepted) prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE)
                            else prompt.dismiss()
                        )
                    }
                )
                return result
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                callbacks.onDialogRequested(
                    BrowserDialogRequest.FileUpload { uris ->
                        if (uris.isNullOrEmpty()) {
                            result.complete(prompt.dismiss())
                        } else {
                            result.complete(prompt.confirm(appContext, uris))
                        }
                    }
                )
                return result
            }
        }

        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onActivated(
                session: GeckoSession,
                mediaSession: MediaSession
            ) {
                activeMediaSession = mediaSession
                callbacks.onMediaActivated(id, mediaSession)
            }

            override fun onDeactivated(
                session: GeckoSession,
                mediaSession: MediaSession
            ) {
                if (activeMediaSession === mediaSession) {
                    activeMediaSession = null
                }
                mediaPlaying = false
                callbacks.onMediaDeactivated(id)
            }

            override fun onMetadata(
                session: GeckoSession,
                mediaSession: MediaSession,
                meta: MediaSession.Metadata
            ) {
                mediaTitle = meta.title
                mediaArtist = meta.artist
                callbacks.onMediaMetadata(id, mediaTitle, mediaArtist, mediaPlaying)
            }

            override fun onPlay(
                session: GeckoSession,
                mediaSession: MediaSession
            ) {
                mediaPlaying = true
                callbacks.onMediaMetadata(id, mediaTitle, mediaArtist, true)
            }

            override fun onPause(
                session: GeckoSession,
                mediaSession: MediaSession
            ) {
                mediaPlaying = false
                callbacks.onMediaMetadata(id, mediaTitle, mediaArtist, false)
            }

            override fun onStop(
                session: GeckoSession,
                mediaSession: MediaSession
            ) {
                mediaPlaying = false
                callbacks.onMediaDeactivated(id)
            }
        }
    }
}
