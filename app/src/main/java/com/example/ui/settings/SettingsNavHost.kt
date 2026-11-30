package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermDeviceInformation
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.prefs.AnomahTheme
import com.example.data.prefs.BridgeMode
import com.example.data.prefs.NewTabWallpaper
import com.example.data.prefs.SearchEngine
import com.example.data.prefs.SecurityLevel
import com.example.data.prefs.UserPreferences
import com.example.tor.TorConnectionState
import com.example.tor.TorState
import kotlinx.serialization.Serializable

@Serializable
object SettingsOverviewRoute

@Serializable
object TorBridgesRoute

@Serializable
object SecurityLevelRoute

@Serializable
object AppearanceRoute

@Serializable
object SearchEngineRoute

@Serializable
object PermissionsRoute

@Composable
fun SettingsFlowScreen(
    torState: TorState,
    preferences: UserPreferences,
    totalTrackersBlocked: Int,
    initialStartOnBridges: Boolean = false,
    onCloseSettings: () -> Unit,
    onConnectTor: () -> Unit,
    onDisconnectTor: () -> Unit,
    onOpenCircuitSheet: () -> Unit,
    onRequestClearSession: () -> Unit,
    onSetBridgeConfig: (BridgeMode, String) -> Unit,
    onSetSecurityLevel: (SecurityLevel) -> Unit,
    onSetShieldEnabled: (Boolean) -> Unit,
    onSetHttpsOnly: (Boolean) -> Unit,
    onSetAntiFingerprinting: (Boolean) -> Unit,
    onSetWebRtcDisabled: (Boolean) -> Unit,
    onSetSearchEngine: (SearchEngine) -> Unit,
    onSetTheme: (AnomahTheme) -> Unit,
    onSetWallpaper: (NewTabWallpaper) -> Unit,
    onSetDesktopDefault: (Boolean) -> Unit,
    onSetBackgroundMedia: (Boolean) -> Unit,
    onSetAutoConnectTor: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val startDestination: Any = if (initialStartOnBridges) TorBridgesRoute else SettingsOverviewRoute

    BackHandler {
        if (!navController.popBackStack()) {
            onCloseSettings()
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        NavHost(
            navController = navController,
            startDestination = startDestination
        ) {
            composable<SettingsOverviewRoute> {
                SettingsOverviewScreen(
                    torState = torState,
                    preferences = preferences,
                    totalTrackersBlocked = totalTrackersBlocked,
                    onBack = onCloseSettings,
                    onOpenTorBridges = { navController.navigate(TorBridgesRoute) },
                    onOpenCircuitInfo = onOpenCircuitSheet,
                    onOpenSecurityLevel = { navController.navigate(SecurityLevelRoute) },
                    onOpenSearchEngine = { navController.navigate(SearchEngineRoute) },
                    onOpenAppearance = { navController.navigate(AppearanceRoute) },
                    onOpenPermissions = { navController.navigate(PermissionsRoute) },
                    onSetShieldEnabled = onSetShieldEnabled,
                    onSetHttpsOnly = onSetHttpsOnly,
                    onSetAntiFingerprinting = onSetAntiFingerprinting,
                    onSetWebRtcDisabled = onSetWebRtcDisabled,
                    onSetDesktopDefault = onSetDesktopDefault,
                    onSetBackgroundMedia = onSetBackgroundMedia,
                    onRequestClearSession = onRequestClearSession
                )
            }

            composable<TorBridgesRoute> {
                TorBridgesSettingsScreen(
                    torState = torState,
                    preferences = preferences,
                    onBack = {
                        if (!navController.popBackStack()) onCloseSettings()
                    },
                    onConnectTor = onConnectTor,
                    onDisconnectTor = onDisconnectTor,
                    onSetBridgeConfig = onSetBridgeConfig,
                    onSetAutoConnectTor = onSetAutoConnectTor
                )
            }

            composable<SecurityLevelRoute> {
                SecurityLevelSettingsScreen(
                    currentLevel = preferences.securityLevel,
                    onSelectLevel = onSetSecurityLevel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<SearchEngineRoute> {
                SearchEngineSettingsScreen(
                    currentEngine = preferences.searchEngine,
                    onSelectEngine = onSetSearchEngine,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<AppearanceRoute> {
                AppearanceSettingsScreen(
                    currentTheme = preferences.theme,
                    currentWallpaper = preferences.wallpaper,
                    onSelectTheme = onSetTheme,
                    onSelectWallpaper = onSetWallpaper,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<PermissionsRoute> {
                MediaPermissionsSettingsScreen(
                    backgroundMediaEnabled = preferences.backgroundMediaControls,
                    onSetBackgroundMedia = onSetBackgroundMedia,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsOverviewScreen(
    torState: TorState,
    preferences: UserPreferences,
    totalTrackersBlocked: Int,
    onBack: () -> Unit,
    onOpenTorBridges: () -> Unit,
    onOpenCircuitInfo: () -> Unit,
    onOpenSecurityLevel: () -> Unit,
    onOpenSearchEngine: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenPermissions: () -> Unit,
    onSetShieldEnabled: (Boolean) -> Unit,
    onSetHttpsOnly: (Boolean) -> Unit,
    onSetAntiFingerprinting: (Boolean) -> Unit,
    onSetWebRtcDisabled: (Boolean) -> Unit,
    onSetDesktopDefault: (Boolean) -> Unit,
    onSetBackgroundMedia: (Boolean) -> Unit,
    onRequestClearSession: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Tor & Network
            item {
                SettingsGroupCard(title = "Tor & Network") {
                    SettingsNavRow(
                        icon = Icons.Rounded.VpnLock,
                        title = "Tor Connection & Bridges",
                        subtitle = when (torState.connectionState) {
                            TorConnectionState.CONNECTED -> "Connected • ${preferences.bridgeMode.label}"
                            TorConnectionState.BOOTSTRAPPING -> "Bootstrapping ${torState.bootstrapProgress}%"
                            else -> "Disconnected • ${preferences.bridgeMode.label}"
                        },
                        onClick = onOpenTorBridges,
                        testTag = "settings_tor_bridges_row"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Hub,
                        title = "Circuit Info",
                        subtitle = if (torState.circuitPath.isNotEmpty()) {
                            torState.circuitPath.joinToString(" → ") { it.nickname }
                        } else if (torState.isConnected) {
                            "3-hop circuit active"
                        } else {
                            "Connect Tor to inspect path"
                        },
                        onClick = onOpenCircuitInfo
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Security,
                        title = "Security Level",
                        subtitle = preferences.securityLevel.label,
                        onClick = onOpenSecurityLevel
                    )
                }
            }

            // 2. Privacy & Shield
            item {
                SettingsGroupCard(title = "Privacy & Shield") {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Shield,
                        title = "Tracking & Ad Shield",
                        subtitle = "Active • $totalTrackersBlocked trackers blocked",
                        checked = preferences.shieldEnabled,
                        onCheckedChange = onSetShieldEnabled
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Lock,
                        title = "HTTPS-Only Mode",
                        subtitle = "Upgrade clearnet requests automatically",
                        checked = preferences.httpsOnlyMode,
                        onCheckedChange = onSetHttpsOnly
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VerifiedUser,
                        title = "Anti-Fingerprinting",
                        subtitle = "Gecko resistFingerprinting enforced",
                        checked = preferences.antiFingerprinting,
                        onCheckedChange = onSetAntiFingerprinting
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Router,
                        title = "WebRTC IP Leak Lock",
                        subtitle = if (preferences.webRtcDisabled) "Disabled (Locked)" else "Enabled",
                        checked = preferences.webRtcDisabled,
                        onCheckedChange = onSetWebRtcDisabled
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.CleaningServices,
                        title = "Clear Session Data",
                        subtitle = "Wipe ephemeral tabs, cookies & cache",
                        onClick = onRequestClearSession,
                        testTag = "settings_clear_session_row"
                    )
                }
            }

            // 3. General & Appearance
            item {
                SettingsGroupCard(title = "General & Appearance") {
                    SettingsNavRow(
                        icon = Icons.Rounded.Search,
                        title = "Search Engine",
                        subtitle = preferences.searchEngine.label,
                        onClick = onOpenSearchEngine
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Palette,
                        title = "Themes & Wallpapers",
                        subtitle = "${preferences.theme.label} • ${preferences.wallpaper.label}",
                        onClick = onOpenAppearance,
                        testTag = "settings_appearance_row"
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.DesktopWindows,
                        title = "Desktop Site Default",
                        subtitle = "Request desktop viewport on new tabs",
                        checked = preferences.desktopSiteDefault,
                        onCheckedChange = onSetDesktopDefault
                    )
                }
            }

            // 4. Media & Permissions
            item {
                SettingsGroupCard(title = "Media & Permissions") {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Background Media Controls",
                        subtitle = "Lock-screen & notification playback bar",
                        checked = preferences.backgroundMediaControls,
                        onCheckedChange = onSetBackgroundMedia
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.PermDeviceInformation,
                        title = "Site Permissions Status",
                        subtitle = "Camera, Microphone, Location & Notifications",
                        onClick = onOpenPermissions
                    )
                }
            }

            // 5. About Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            shape = MaterialTheme.shapes.large
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.anomah_tor_logo_1796047665875),
                            contentDescription = stringResource(R.string.cd_anomah_emblem),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = stringResource(R.string.app_version_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.creator_signature),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "GeckoView Engine + Native Tor Onion Routing",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TorBridgesSettingsScreen(
    torState: TorState,
    preferences: UserPreferences,
    onBack: () -> Unit,
    onConnectTor: () -> Unit,
    onDisconnectTor: () -> Unit,
    onSetBridgeConfig: (BridgeMode, String) -> Unit,
    onSetAutoConnectTor: (Boolean) -> Unit
) {
    var selectedMode by remember(preferences.bridgeMode) { mutableStateOf(preferences.bridgeMode) }
    var bridgeText by remember(preferences.customBridgeLines) { mutableStateOf(preferences.customBridgeLines) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tor & Bridges") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Status: ${torState.connectionState.name} (${torState.bootstrapProgress}%)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = torState.bootstrapSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = if (torState.isConnected || torState.isConnecting) onDisconnectTor else onConnectTor,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (torState.isConnected || torState.isConnecting) "Disconnect" else "Connect Tor")
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = "Connection Behavior") {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VpnLock,
                        title = "Auto-Connect on Launch",
                        subtitle = "Bootstrap Tor automatically when app starts",
                        checked = preferences.autoConnectTor,
                        onCheckedChange = onSetAutoConnectTor
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Bridge & Pluggable Transport") {
                    BridgeMode.entries.forEachIndexed { idx, mode ->
                        if (idx > 0) SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMode = mode }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    mode.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (selectedMode != BridgeMode.NONE) {
                item {
                    OutlinedTextField(
                        value = bridgeText,
                        onValueChange = { bridgeText = it },
                        label = { Text("Bridge Lines (one per line)") },
                        placeholder = { Text("obfs4 <ip>:<port> <fingerprint> cert=... iat-mode=0") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Button(
                    onClick = {
                        onSetBridgeConfig(selectedMode, bridgeText)
                        onBack()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_bridge_config_button")
                ) {
                    Text("Save Bridge Configuration")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecurityLevelSettingsScreen(
    currentLevel: SecurityLevel,
    onSelectLevel: (SecurityLevel) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Security Level") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecurityLevel.entries.forEach { level ->
                val selected = level == currentLevel
                Surface(
                    onClick = { onSelectLevel(level) },
                    shape = MaterialTheme.shapes.large,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = MaterialTheme.shapes.large
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = { onSelectLevel(level) })
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(level.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                level.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchEngineSettingsScreen(
    currentEngine: SearchEngine,
    onSelectEngine: (SearchEngine) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search Engine") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SearchEngine.entries.forEach { engine ->
                val selected = engine == currentEngine
                Surface(
                    onClick = { onSelectEngine(engine) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selected, onClick = { onSelectEngine(engine) })
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(engine.label, style = MaterialTheme.typography.titleSmall)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = engine.hostBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSettingsScreen(
    currentTheme: AnomahTheme,
    currentWallpaper: NewTabWallpaper,
    onSelectTheme: (AnomahTheme) -> Unit,
    onSelectWallpaper: (NewTabWallpaper) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Themes & Wallpapers") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Text("App Theme", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AnomahTheme.entries) { theme ->
                        val selected = theme == currentTheme
                        Surface(
                            onClick = { onSelectTheme(theme) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = MaterialTheme.shapes.medium
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(theme.label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            item {
                Text("New Tab Gradient Wallpaper", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NewTabWallpaper.entries.forEach { wallpaper ->
                        val selected = wallpaper == currentWallpaper
                        Surface(
                            onClick = { onSelectWallpaper(wallpaper) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelectWallpaper(wallpaper) }
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(wallpaper.label, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaPermissionsSettingsScreen(
    backgroundMediaEnabled: Boolean,
    onSetBackgroundMedia: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val cameraGranted = isGranted(Manifest.permission.CAMERA)
    val micGranted = isGranted(Manifest.permission.RECORD_AUDIO)
    val locationGranted = isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
    val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        isGranted(Manifest.permission.POST_NOTIFICATIONS)
    } else true

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Media & Permissions") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsGroupCard(title = "Media Playback") {
                SettingsSwitchRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Background Media Controls",
                    subtitle = "Show lock-screen & notification controls during HTML5 audio/video",
                    checked = backgroundMediaEnabled,
                    onCheckedChange = onSetBackgroundMedia
                )
            }

            SettingsGroupCard(title = "Live Device Permissions") {
                PermissionStatusRow("Camera", cameraGranted)
                SettingsDivider()
                PermissionStatusRow("Microphone", micGranted)
                SettingsDivider()
                PermissionStatusRow("Approximate Location", locationGranted)
                SettingsDivider()
                PermissionStatusRow("Notifications", notifGranted)
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Open Android App Settings")
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = if (granted) "Granted" else "Ask When Needed",
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}
