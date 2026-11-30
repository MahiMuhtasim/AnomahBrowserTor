package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.browser.TabUiState
import com.example.tor.TorState
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

@Composable
fun GeckoViewViewport(
    session: GeckoSession?,
    modifier: Modifier = Modifier
) {
    if (session == null) {
        Box(modifier = modifier.fillMaxSize())
        return
    }
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            GeckoView(ctx).apply {
                setSession(session)
            }
        },
        update = { view ->
            if (view.session !== session) {
                view.setSession(session)
            }
        }
    )
}

@Composable
fun BrowserTopOmnibox(
    tab: TabUiState,
    torState: TorState,
    shieldEnabled: Boolean,
    findInPageVisible: Boolean,
    findQuery: String,
    onUrlSubmit: (String) -> Unit,
    onReloadStop: () -> Unit,
    onSecurityBadgeClick: () -> Unit,
    onShieldBadgeClick: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onFindClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    var textInput by remember(tab.id, tab.url, tab.isHome) {
        mutableStateOf(if (tab.isHome) "" else tab.url)
    }

    LaunchedEffect(tab.url, isFocused) {
        if (!isFocused) {
            textInput = if (tab.isHome) "" else tab.url
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("browser_omnibox"),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Omnibox Pill
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(
                            width = 1.dp,
                            color = if (isFocused) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            },
                            shape = RoundedCornerShape(22.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Padlock / .onion / Tor status badge
                        IconButton(
                            onClick = onSecurityBadgeClick,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("omnibox_security_badge")
                        ) {
                            when {
                                tab.isOnion -> {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = ".ON",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                tab.isHome -> {
                                    Icon(
                                        imageVector = Icons.Rounded.VpnKey,
                                        contentDescription = stringResource(R.string.cd_security_lock),
                                        tint = if (torState.isConnected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                tab.isSecure -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = stringResource(R.string.cd_security_lock),
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = stringResource(R.string.cd_security_lock),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (textInput.isEmpty()) {
                                Text(
                                    text = if (torState.isConnected) {
                                        "Search or enter .onion / URL"
                                    } else {
                                        "Tor ${torState.bootstrapProgress}% • Enter URL"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        focusManager.clearFocus()
                                        onUrlSubmit(textInput)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { focusState ->
                                        isFocused = focusState.isFocused
                                    }
                                    .testTag("omnibox_url_input")
                            )
                        }

                        if (isFocused && textInput.isNotEmpty()) {
                            IconButton(
                                onClick = { textInput = "" },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear URL",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Shield Pill inside Omnibox
                        Surface(
                            onClick = onShieldBadgeClick,
                            shape = CircleShape,
                            color = if (shieldEnabled) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.testTag("omnibox_shield_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = stringResource(R.string.cd_shield_badge),
                                    tint = if (shieldEnabled) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                if (tab.blockedTrackersOnTab > 0) {
                                    Text(
                                        text = "${tab.blockedTrackersOnTab}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // Reload / Stop button
                if (!tab.isHome) {
                    IconButton(
                        onClick = onReloadStop,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("omnibox_reload_button")
                    ) {
                        Icon(
                            imageVector = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_reload_stop),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Find in Page Bar
            AnimatedVisibility(visible = findInPageVisible && !tab.isHome) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FindInPage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    BasicTextField(
                        value = findQuery,
                        onValueChange = onFindQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        decorationBox = { inner ->
                            if (findQuery.isEmpty()) {
                                Text(
                                    text = "Find in page…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            inner()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("find_in_page_input")
                    )
                    IconButton(onClick = { onFindNext(false) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { onFindNext(true) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                    }
                    IconButton(
                        onClick = onFindClose,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("find_in_page_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close find in page")
                    }
                }
            }

            // Slim Loading Bar
            if (tab.isLoading && !tab.isHome) {
                LinearProgressIndicator(
                    progress = { (tab.progress.coerceIn(5, 100) / 100f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
fun BrowserBottomNavBar(
    tab: TabUiState,
    tabCount: Int,
    isBookmarked: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onTabsClick: () -> Unit,
    onNewIdentityClick: () -> Unit,
    onNewTab: () -> Unit,
    onToggleDesktop: () -> Unit,
    onFindInPage: () -> Unit,
    onShareUrl: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenCircuitInfo: () -> Unit,
    onOpenConnectionGate: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var overflowOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = !tab.isHome,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }

                IconButton(
                    onClick = onForward,
                    enabled = !tab.isHome && tab.canGoForward,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_forward")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.cd_forward)
                    )
                }

                IconButton(
                    onClick = onHome,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_home")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = stringResource(R.string.cd_home),
                        tint = if (tab.isHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }

                // Tab Counter Button
                IconButton(
                    onClick = onTabsClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_tabs")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                width = 1.8.dp,
                                color = MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(6.dp)
                            )
                    ) {
                        Text(
                            text = tabCount.coerceAtMost(99).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Quick New Identity Button
                IconButton(
                    onClick = onNewIdentityClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_new_identity")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = stringResource(R.string.cd_new_identity),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                // Grouped Overflow Menu
                Box {
                    IconButton(
                        onClick = { overflowOpen = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nav_overflow_menu")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_menu)
                        )
                    }

                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false }
                    ) {
                        // Group 1: Tab Actions
                        MenuSectionLabel("Tab Actions")
                        DropdownMenuItem(
                            text = { Text("New Tab") },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onNewTab()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (tab.isDesktopMode) "Mobile Site" else "Desktop Site") },
                            leadingIcon = { Icon(Icons.Rounded.DesktopWindows, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onToggleDesktop()
                            }
                        )
                        if (!tab.isHome) {
                            DropdownMenuItem(
                                text = { Text("Find in Page") },
                                leadingIcon = { Icon(Icons.Rounded.FindInPage, contentDescription = null) },
                                onClick = {
                                    overflowOpen = false
                                    onFindInPage()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share URL") },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    overflowOpen = false
                                    onShareUrl()
                                }
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        // Group 2: Library
                        MenuSectionLabel("Library")
                        if (!tab.isHome) {
                            DropdownMenuItem(
                                text = { Text(if (isBookmarked) "Remove Bookmark" else "Add Bookmark") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    overflowOpen = false
                                    onToggleBookmark()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Bookmarks") },
                            leadingIcon = { Icon(Icons.Rounded.Bookmarks, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onOpenBookmarks()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Downloads") },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onOpenDownloads()
                            }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        // Group 3: Privacy & Tor
                        MenuSectionLabel("Privacy & Tor")
                        DropdownMenuItem(
                            text = { Text("Tor Circuit Path") },
                            leadingIcon = { Icon(Icons.Rounded.Hub, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onOpenCircuitInfo()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Tor Connection & Bridges") },
                            leadingIcon = { Icon(Icons.Rounded.Shield, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onOpenConnectionGate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Tor Identity") },
                            leadingIcon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onNewIdentityClick()
                            }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        // Group 4: Settings
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                onOpenSettings()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuSectionLabel(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}
