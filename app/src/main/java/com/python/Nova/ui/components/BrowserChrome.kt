package com.python.Nova.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.SwipeDown
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import com.python.Nova.R
import com.python.Nova.browser.UrlUtils
import com.python.Nova.model.BrowserScreen
import com.python.Nova.model.BrowserTab
import com.python.Nova.model.HttpWarningState
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.model.PasswordPromptState
import com.python.Nova.model.SitePermissionPrompt
import com.python.Nova.model.SslErrorDialogState
import com.python.Nova.model.ToolbarAction
import com.python.Nova.model.TranslationState
import com.python.Nova.ui.theme.JetBrainsMonoFamily
import com.python.Nova.ui.theme.LocalNovaStrings
import com.python.Nova.ui.theme.NovaDanger
import com.python.Nova.ui.theme.NovaEmerald
import com.python.Nova.ui.theme.NovaIndigoDeep

@Composable
fun NovaTopBar(
    activeTab: BrowserTab,
    tabCount: Int,
    suggestions: List<String>,
    onMenuClick: () -> Unit,
    onAddressSubmit: (String) -> Unit,
    onQueryChanged: (String) -> Unit,
    onTabSwitcherClick: () -> Unit,
    onSwipeTab: (Int) -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScanClick: () -> Unit,
    onBackClick: () -> Unit = {},
    onForwardClick: () -> Unit = {},
    onHomeClick: () -> Unit = {},
    onReloadOrStopClick: () -> Unit = {},
    onExitClick: () -> Unit = {},
    addressFocusRequester: FocusRequester? = null,
    clearFocusSignal: Int = 0,
    onAddressFocusChanged: (Boolean) -> Unit = {}
) {
    val isHome = activeTab.url == NOVA_HOME_URL
    var isFocused by remember { mutableStateOf(false) }
    var textFieldValue by remember {
        val initial = if (isHome) "" else UrlUtils.displayHost(activeTab.url)
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    LaunchedEffect(activeTab.id, activeTab.url) {
        if (!isFocused) {
            val display = if (isHome) "" else UrlUtils.displayHost(activeTab.url)
            textFieldValue = TextFieldValue(display, TextRange(display.length))
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val dismissInput: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }
    LaunchedEffect(clearFocusSignal) {
        if (clearFocusSignal > 0 && isFocused) {
            dismissInput()
        }
    }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 3-dot menu button on the LEFT as requested
            IconButton(
                onClick = {
                    dismissInput()
                    onMenuClick()
                },
                modifier = Modifier.testTag("menu_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Open menu drawer",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            // Rounded address bar with swipe-to-switch-tabs
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .let { base ->
                        if (!isFocused) {
                            base.pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onDragStart = { dragAccum = 0f },
                                    onDragEnd = {
                                        if (dragAccum > 120f) onSwipeTab(-1)
                                        else if (dragAccum < -120f) onSwipeTab(1)
                                        dragAccum = 0f
                                    },
                                    onHorizontalDrag = { _, dragAmount ->
                                        dragAccum += dragAmount
                                    }
                                )
                            }
                        } else {
                            base
                        }
                    }
                    .testTag("address_bar"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // HTTPS padlock / incognito / search icon
                    val leadingIcon = when {
                        activeTab.isIncognito && isHome -> Icons.Rounded.VisibilityOff
                        isHome -> Icons.Outlined.Search
                        UrlUtils.isHttps(activeTab.url) -> Icons.Rounded.Lock
                        else -> Icons.Outlined.LockOpen
                    }
                    val leadingTint = when {
                        activeTab.isIncognito -> MaterialTheme.colorScheme.primary
                        isHome -> MaterialTheme.colorScheme.onSurfaceVariant
                        UrlUtils.isHttps(activeTab.url) -> NovaEmerald
                        else -> NovaDanger
                    }
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = if (!isHome && UrlUtils.isHttps(activeTab.url)) "Secure HTTPS" else "Connection",
                        tint = leadingTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))

                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        val strings = LocalNovaStrings.current
                        if (textFieldValue.text.isEmpty() && !isFocused) {
                            Text(
                                text = if (activeTab.isIncognito) strings.searchPrivately else strings.searchOrEnterUrl,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val submitCurrent: () -> Unit = {
                            val submitted = textFieldValue.text
                            dismissInput()
                            if (submitted.isNotBlank()) {
                                onAddressSubmit(submitted)
                            }
                        }
                        BasicTextField(
                            value = textFieldValue,
                            onValueChange = { updated ->
                                textFieldValue = updated
                                onQueryChanged(updated.text)
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = if (isFocused) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                                autoCorrectEnabled = false
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { submitCurrent() },
                                onSearch = { submitCurrent() },
                                onDone = { submitCurrent() },
                                onSend = { submitCurrent() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .let { if (addressFocusRequester != null) it.focusRequester(addressFocusRequester) else it }
                                .onFocusChanged { fs ->
                                    val changed = fs.isFocused != isFocused
                                    isFocused = fs.isFocused
                                    if (changed) onAddressFocusChanged(fs.isFocused)
                                    if (fs.isFocused) {
                                        val raw = if (isHome) "" else activeTab.url
                                        textFieldValue = TextFieldValue(raw, TextRange(0, raw.length))
                                        keyboardController?.show()
                                    } else {
                                        val display = if (isHome) "" else UrlUtils.displayHost(activeTab.url)
                                        textFieldValue = TextFieldValue(display, TextRange(display.length))
                                        onQueryChanged("")
                                    }
                                }
                                .testTag("address_input")
                        )
                    }

                    if (isFocused && textFieldValue.text.isNotEmpty()) {
                        IconButton(onClick = {
                            textFieldValue = TextFieldValue("")
                            onQueryChanged("")
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear address",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (isHome) {
                        IconButton(onClick = {
                            dismissInput()
                            onVoiceSearchClick()
                        }) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = "Voice search",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            dismissInput()
                            onQrScanClick()
                        }) {
                            Icon(
                                imageVector = Icons.Outlined.QrCodeScanner,
                                contentDescription = "Scan QR code",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (activeTab.blockedCount > 0) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = "Blocked trackers",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "${activeTab.blockedCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fixed navigation row: Back, Forward, Home, Refresh/Stop, Exit, right beside Tab count button
        NovaNavButtonsRow(
            tabCount = tabCount,
            canGoBack = activeTab.canGoBack || !isHome,
            canGoForward = activeTab.canGoForward,
            isLoading = activeTab.isLoading,
            isHome = isHome,
            onBackClick = onBackClick,
            onForwardClick = onForwardClick,
            onHomeClick = onHomeClick,
            onReloadOrStopClick = onReloadOrStopClick,
            onExitClick = onExitClick,
            onTabSwitcherClick = onTabSwitcherClick
        )

        // Suggestions dropdown
        AnimatedVisibility(
            visible = isFocused && suggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState())
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(vertical = 4.dp)
            ) {
                suggestions.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                dismissInput()
                                onAddressSubmit(item)
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.startsWith("http")) Icons.Outlined.Public else Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Slim loading progress bar
        if (activeTab.isLoading && !isHome) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent
            )
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 0.5.dp)
        }
    }
}

@Composable
fun NovaBottomBar(
    actions: List<ToolbarAction>,
    tabCount: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isLoading: Boolean,
    isHome: Boolean,
    autoScrollActive: Boolean,
    blueLightActive: Boolean,
    onActionClick: (ToolbarAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalNovaStrings.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    actions.forEach { action ->
                        val enabled = when (action) {
                            ToolbarAction.BACK -> canGoBack || !isHome
                            ToolbarAction.FORWARD -> canGoForward
                            ToolbarAction.TRANSLATE, ToolbarAction.AUTO_SCROLL, ToolbarAction.SHARE -> !isHome
                            else -> true
                        }
                        val tint = when {
                            action == ToolbarAction.PANIC -> NovaDanger
                            action == ToolbarAction.HOME && isHome -> MaterialTheme.colorScheme.primary
                            action == ToolbarAction.AUTO_SCROLL && autoScrollActive -> MaterialTheme.colorScheme.primary
                            action == ToolbarAction.NIGHT_FILTER && blueLightActive -> MaterialTheme.colorScheme.primary
                            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        val icon = when (action) {
                            ToolbarAction.BACK -> Icons.AutoMirrored.Rounded.ArrowBack
                            ToolbarAction.FORWARD -> Icons.AutoMirrored.Rounded.ArrowForward
                            ToolbarAction.HOME -> if (isHome) Icons.Rounded.Home else Icons.Outlined.Home
                            ToolbarAction.RELOAD -> if (isLoading && !isHome) Icons.Rounded.Close else Icons.Rounded.Refresh
                            ToolbarAction.TABS -> Icons.Rounded.MoreVert
                            ToolbarAction.BOOKMARKS -> Icons.Outlined.BookmarkBorder
                            ToolbarAction.TRANSLATE -> Icons.Outlined.Translate
                            ToolbarAction.SPLIT_SCREEN -> Icons.Outlined.Splitscreen
                            ToolbarAction.AUTO_SCROLL -> Icons.Outlined.SwipeDown
                            ToolbarAction.DOWNLOADS -> Icons.Outlined.Download
                            ToolbarAction.MEDIA -> Icons.Outlined.VideoLibrary
                            ToolbarAction.SHARE -> Icons.Outlined.Share
                            ToolbarAction.PAGE_TOOLS -> Icons.Outlined.Tune
                            ToolbarAction.NIGHT_FILTER -> Icons.Outlined.Bedtime
                            ToolbarAction.PANIC -> Icons.Rounded.Warning
                        }
                        val contentDesc = when (action) {
                            ToolbarAction.BACK -> strings.back
                            ToolbarAction.FORWARD -> strings.forward
                            ToolbarAction.HOME -> strings.home
                            ToolbarAction.RELOAD -> if (isLoading && !isHome) strings.stop else strings.reload
                            else -> action.label
                        }
                        IconButton(
                            onClick = { onActionClick(action) },
                            enabled = enabled,
                            modifier = Modifier.testTag("toolbar_${action.name.lowercase()}")
                        ) {
                            if (action == ToolbarAction.TABS) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .border(1.6.dp, tint, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (tabCount > 99) "∞" else "$tabCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tint
                                    )
                                }
                            } else {
                                Icon(imageVector = icon, contentDescription = contentDesc, tint = tint)
                            }
                        }
                    }
                }
            }
        }
}

@Composable
fun NovaNavButtonsRow(
    tabCount: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isLoading: Boolean,
    isHome: Boolean,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onReloadOrStopClick: () -> Unit,
    onExitClick: () -> Unit,
    onTabSwitcherClick: () -> Unit,
    showMenuButton: Boolean = false,
    onMenuClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalNovaStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showMenuButton) {
            NavPillButton(
                icon = Icons.Rounded.MoreVert,
                contentDesc = "Open menu drawer",
                enabled = true,
                tint = MaterialTheme.colorScheme.onSurface,
                testTag = "onehand_menu_button",
                onClick = onMenuClick
            )
        }
        NavPillButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDesc = strings.back,
            enabled = canGoBack,
            tint = if (canGoBack) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
            testTag = "nav_back_button",
            onClick = onBackClick
        )
        NavPillButton(
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDesc = strings.forward,
            enabled = canGoForward,
            tint = if (canGoForward) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
            testTag = "nav_forward_button",
            onClick = onForwardClick
        )
        NavPillButton(
            icon = if (isHome) Icons.Rounded.Home else Icons.Outlined.Home,
            contentDesc = strings.home,
            enabled = true,
            tint = if (isHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            testTag = "nav_home_button",
            onClick = onHomeClick
        )
        NavPillButton(
            icon = if (isLoading && !isHome) Icons.Rounded.Close else Icons.Rounded.Refresh,
            contentDesc = if (isLoading && !isHome) strings.stop else strings.reload,
            enabled = true,
            tint = MaterialTheme.colorScheme.onSurface,
            testTag = "nav_reload_button",
            onClick = onReloadOrStopClick
        )
        NavPillButton(
            icon = Icons.Rounded.PowerSettingsNew,
            contentDesc = strings.exit,
            enabled = true,
            tint = NovaDanger,
            testTag = "nav_exit_button",
            onClick = onExitClick
        )
        IconButton(
            onClick = onTabSwitcherClick,
            modifier = Modifier.testTag("tab_switcher_button")
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .border(
                        width = 1.6.dp,
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (tabCount > 99) "∞" else "$tabCount",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun NavPillButton(
    icon: ImageVector,
    contentDesc: String,
    enabled: Boolean,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (enabled) 0.72f else 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
fun NovaOneHandedBottomBar(
    activeTab: BrowserTab,
    tabCount: Int,
    suggestions: List<String>,
    onMenuClick: () -> Unit,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit = {},
    onReloadOrStopClick: () -> Unit,
    onExitClick: () -> Unit = {},
    onAddressSubmit: (String) -> Unit,
    onQueryChanged: (String) -> Unit,
    onTabSwitcherClick: () -> Unit,
    onSwipeTab: (Int) -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScanClick: () -> Unit,
    addressFocusRequester: FocusRequester? = null,
    clearFocusSignal: Int = 0,
    onAddressFocusChanged: (Boolean) -> Unit = {}
) {
    val strings = LocalNovaStrings.current
    val isHome = activeTab.url == NOVA_HOME_URL
    var isFocused by remember { mutableStateOf(false) }
    var textFieldValue by remember {
        val initial = if (isHome) "" else UrlUtils.displayHost(activeTab.url)
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    LaunchedEffect(activeTab.id, activeTab.url) {
        if (!isFocused) {
            val display = if (isHome) "" else UrlUtils.displayHost(activeTab.url)
            textFieldValue = TextFieldValue(display, TextRange(display.length))
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val dismissInput: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }
    LaunchedEffect(clearFocusSignal) {
        if (clearFocusSignal > 0 && isFocused) {
            dismissInput()
        }
    }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val canGoBack = activeTab.canGoBack || !isHome
    val canGoForward = activeTab.canGoForward

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Suggestions appear ABOVE the bottom search bar when typing, always above the keyboard.
            AnimatedVisibility(
                visible = isFocused && suggestions.isNotEmpty(),
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(vertical = 4.dp)
                ) {
                    suggestions.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    dismissInput()
                                    onAddressSubmit(item)
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.startsWith("http")) Icons.Outlined.Public else Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Loading progress bar integrated along the top edge of the bottom dock.
            if (activeTab.isLoading && !isHome) {
                LinearProgressIndicator(
                    progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 0.5.dp)
            }

            // Address bar row at bottom in one-handed mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .padding(horizontal = if (isFocused) 4.dp else 2.dp)
                        .let { base ->
                            if (!isFocused) {
                                base.pointerInput(Unit) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { dragAccum = 0f },
                                        onDragEnd = {
                                            if (dragAccum > 120f) onSwipeTab(-1)
                                            else if (dragAccum < -120f) onSwipeTab(1)
                                            dragAccum = 0f
                                        },
                                        onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount }
                                    )
                                }
                            } else {
                                base
                            }
                        }
                        .testTag("onehand_address_bar"),
                    shape = RoundedCornerShape(21.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val leadingIcon = when {
                            activeTab.isIncognito && isHome -> Icons.Rounded.VisibilityOff
                            isHome -> Icons.Outlined.Search
                            UrlUtils.isHttps(activeTab.url) -> Icons.Rounded.Lock
                            else -> Icons.Outlined.LockOpen
                        }
                        val leadingTint = when {
                            activeTab.isIncognito -> MaterialTheme.colorScheme.primary
                            isHome -> MaterialTheme.colorScheme.onSurfaceVariant
                            UrlUtils.isHttps(activeTab.url) -> NovaEmerald
                            else -> NovaDanger
                        }
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = if (!isHome && UrlUtils.isHttps(activeTab.url)) "Secure HTTPS" else "Connection",
                            tint = leadingTint,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))

                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (textFieldValue.text.isEmpty() && !isFocused) {
                                Text(
                                    text = if (activeTab.isIncognito) strings.searchPrivately else strings.searchOrEnterUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val submitCurrent: () -> Unit = {
                                val submitted = textFieldValue.text
                                dismissInput()
                                if (submitted.isNotBlank()) {
                                    onAddressSubmit(submitted)
                                }
                            }
                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { updated ->
                                    textFieldValue = updated
                                    onQueryChanged(updated.text)
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = if (isFocused) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go,
                                    autoCorrectEnabled = false
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = { submitCurrent() },
                                    onSearch = { submitCurrent() },
                                    onDone = { submitCurrent() },
                                    onSend = { submitCurrent() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .let { if (addressFocusRequester != null) it.focusRequester(addressFocusRequester) else it }
                                    .onFocusChanged { fs ->
                                        val changed = fs.isFocused != isFocused
                                        isFocused = fs.isFocused
                                        if (changed) onAddressFocusChanged(fs.isFocused)
                                        if (fs.isFocused) {
                                            val raw = if (isHome) "" else activeTab.url
                                            textFieldValue = TextFieldValue(raw, TextRange(0, raw.length))
                                            keyboardController?.show()
                                        } else {
                                            val display = if (isHome) "" else UrlUtils.displayHost(activeTab.url)
                                            textFieldValue = TextFieldValue(display, TextRange(display.length))
                                            onQueryChanged("")
                                        }
                                    }
                                    .testTag("onehand_address_input")
                            )
                        }

                        if (isFocused) {
                            if (textFieldValue.text.isNotEmpty()) {
                                IconButton(onClick = {
                                    textFieldValue = TextFieldValue("")
                                    onQueryChanged("")
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear address",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    dismissInput()
                                    onVoiceSearchClick()
                                },
                                modifier = Modifier.testTag("onehand_mic_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = "Voice search",
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    dismissInput()
                                    onQrScanClick()
                                },
                                modifier = Modifier.testTag("onehand_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCodeScanner,
                                    contentDescription = "Scan QR code",
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            IconButton(onClick = {
                                dismissInput()
                                onVoiceSearchClick()
                            }) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = "Voice search",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                dismissInput()
                                onQrScanClick()
                            }) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCodeScanner,
                                    contentDescription = "Scan QR code",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Full navigation row at bottom: Menu, Back, Forward, Home, Refresh/Stop, Exit, Tab count
            if (!isFocused) {
                NovaNavButtonsRow(
                    tabCount = tabCount,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    isLoading = activeTab.isLoading,
                    isHome = isHome,
                    onBackClick = onBackClick,
                    onForwardClick = onForwardClick,
                    onHomeClick = onHomeClick,
                    onReloadOrStopClick = onReloadOrStopClick,
                    onExitClick = onExitClick,
                    onTabSwitcherClick = onTabSwitcherClick,
                    showMenuButton = true,
                    onMenuClick = onMenuClick
                )
            }
        }
    }
}

@Composable
fun NovaDrawerContent(
    currentScreen: BrowserScreen,
    adBlockedTotal: Long,
    showHomeItem: Boolean = false,
    onGoHome: () -> Unit = {},
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onNavigate: (BrowserScreen) -> Unit,
    onDownloadWebpage: () -> Unit = {},
    onOpenPageTools: () -> Unit,
    onTranslatePage: () -> Unit,
    onOpenFloatingWindow: () -> Unit = {},
    onOpenTextEditor: () -> Unit = {},
    onPanicClick: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val strings = LocalNovaStrings.current
    ModalDrawerSheet(
        modifier = Modifier.width(308.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.nova_app_logo),
                    contentDescription = "Nova Browser logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

            if (showHomeItem) {
                DrawerEntry(strings.home, Icons.Outlined.Home, false) { onCloseDrawer(); onGoHome() }
            }
            DrawerEntry(strings.newTab, Icons.Rounded.Add, false) { onCloseDrawer(); onNewTab() }
            DrawerEntry(strings.incognitoTab, Icons.Rounded.VisibilityOff, false) { onCloseDrawer(); onNewIncognitoTab() }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

            DrawerEntry(strings.bookmarks, Icons.Outlined.BookmarkBorder, currentScreen == BrowserScreen.BOOKMARKS) {
                onCloseDrawer(); onNavigate(BrowserScreen.BOOKMARKS)
            }
            DrawerEntry(strings.privateBookmarks, Icons.Outlined.Lock, currentScreen == BrowserScreen.PRIVATE_BOOKMARKS) {
                onCloseDrawer(); onNavigate(BrowserScreen.PRIVATE_BOOKMARKS)
            }
            DrawerEntry(strings.history, Icons.Outlined.History, currentScreen == BrowserScreen.HISTORY) {
                onCloseDrawer(); onNavigate(BrowserScreen.HISTORY)
            }
            DrawerEntry(strings.downloads, Icons.Outlined.Download, currentScreen == BrowserScreen.DOWNLOADS) {
                onCloseDrawer(); onNavigate(BrowserScreen.DOWNLOADS)
            }
            DrawerEntry(strings.downloadWebpage, Icons.Outlined.FileDownload, false) {
                onCloseDrawer(); onDownloadWebpage()
            }
            DrawerEntry(strings.offlinePages, Icons.Outlined.OfflinePin, currentScreen == BrowserScreen.OFFLINE_PAGES) {
                onCloseDrawer(); onNavigate(BrowserScreen.OFFLINE_PAGES)
            }
            DrawerEntry(strings.myWebApps, Icons.Outlined.Widgets, currentScreen == BrowserScreen.MY_WEB_APPS) {
                onCloseDrawer(); onNavigate(BrowserScreen.MY_WEB_APPS)
            }
            DrawerEntry(strings.textEditor, Icons.Outlined.Code, false) {
                onCloseDrawer(); onOpenTextEditor()
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

            DrawerEntry(strings.passwords, Icons.Outlined.Key, currentScreen == BrowserScreen.PASSWORDS) {
                onCloseDrawer(); onNavigate(BrowserScreen.PASSWORDS)
            }
            DrawerEntry(strings.mediaVault, Icons.Outlined.FolderSpecial, currentScreen == BrowserScreen.MEDIA_VAULT) {
                onCloseDrawer(); onNavigate(BrowserScreen.MEDIA_VAULT)
            }
            DrawerEntry(strings.elementBlocker, Icons.Outlined.Block, currentScreen == BrowserScreen.ELEMENT_BLOCKER) {
                onCloseDrawer(); onNavigate(BrowserScreen.ELEMENT_BLOCKER)
            }
            DrawerEntry(strings.dataUsage, Icons.Outlined.DataUsage, currentScreen == BrowserScreen.DATA_USAGE) {
                onCloseDrawer(); onNavigate(BrowserScreen.DATA_USAGE)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

            DrawerEntry(strings.openInFloatingWindow, Icons.Outlined.PictureInPictureAlt, false) {
                onCloseDrawer(); onOpenFloatingWindow()
            }
            DrawerEntry(strings.splitScreen, Icons.Outlined.Splitscreen, currentScreen == BrowserScreen.SPLIT_SCREEN) {
                onCloseDrawer(); onNavigate(BrowserScreen.SPLIT_SCREEN)
            }
            DrawerEntry(strings.pdfViewer, Icons.Outlined.PictureAsPdf, currentScreen == BrowserScreen.PDF_VIEWER) {
                onCloseDrawer(); onNavigate(BrowserScreen.PDF_VIEWER)
            }
            DrawerEntry(strings.translatePage, Icons.Outlined.Translate, false) {
                onCloseDrawer(); onTranslatePage()
            }
            DrawerEntry(strings.customToolbar, Icons.Outlined.Build, currentScreen == BrowserScreen.CUSTOM_TOOLBAR) {
                onCloseDrawer(); onNavigate(BrowserScreen.CUSTOM_TOOLBAR)
            }
            DrawerEntry(strings.gesturesAndShortcuts, Icons.Outlined.Gesture, currentScreen == BrowserScreen.GESTURES) {
                onCloseDrawer(); onNavigate(BrowserScreen.GESTURES)
            }
            DrawerEntry(strings.pageTools, Icons.Outlined.Tune, false) {
                onCloseDrawer(); onOpenPageTools()
            }
            DrawerEntry(strings.userScripts, Icons.Outlined.Code, currentScreen == BrowserScreen.USER_SCRIPTS) {
                onCloseDrawer(); onNavigate(BrowserScreen.USER_SCRIPTS)
            }
            DrawerEntry(strings.userAgent, Icons.Rounded.Devices, currentScreen == BrowserScreen.USER_AGENTS) {
                onCloseDrawer(); onNavigate(BrowserScreen.USER_AGENTS)
            }
            DrawerEntry(strings.networkMenu, Icons.Outlined.Security, currentScreen == BrowserScreen.NETWORK) {
                onCloseDrawer(); onNavigate(BrowserScreen.NETWORK)
            }
            DrawerEntry(strings.allSettings, Icons.Outlined.Settings, currentScreen == BrowserScreen.SETTINGS) {
                onCloseDrawer(); onNavigate(BrowserScreen.SETTINGS)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

            DrawerEntry(strings.panicButton, Icons.Rounded.Warning, false) {
                onCloseDrawer(); onPanicClick()
            }
        }
    }
}

@Composable
private fun DrawerEntry(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        icon = {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(21.dp))
        },
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = NavigationDrawerItemDefaults.colors(
            unselectedContainerColor = Color.Transparent,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        modifier = Modifier.height(48.dp)
    )
}

@Composable
fun FindInPageBar(
    onSearch: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf(TextFieldValue("")) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissFind: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.text.isEmpty()) {
                    Text("Find in page", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { updated ->
                        query = updated
                        onSearch(updated.text)
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            onSearch(query.text)
                            dismissFind()
                        },
                        onDone = { dismissFind() }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            IconButton(onClick = onPrev) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous match", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onNext) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next match", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = {
                dismissFind()
                onClose()
            }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close find bar", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun SslErrorDialog(
    state: SslErrorDialogState,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = NovaDanger) },
        title = { Text("Connection blocked") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.host.ifBlank { state.url },
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(text = state.reason, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "For your security, Nova Browser never bypasses SSL/TLS certificate errors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Go back safely")
            }
        }
    )
}

@Composable
fun SitePermissionDialog(
    prompt: SitePermissionPrompt,
    onResolve: (allow: Boolean, remember: Boolean) -> Unit
) {
    var rememberChoice by remember(prompt) { mutableStateOf(prompt.allowRemember && !prompt.isIncognito) }
    AlertDialog(
        onDismissRequest = { onResolve(false, false) },
        icon = { Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(prompt.titleOverride ?: "Site permission request") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = prompt.messageOverride ?: "${prompt.origin} wants to access: ${prompt.resources.joinToString(", ")}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (prompt.isIncognito || !prompt.allowRemember) {
                    Text(
                        text = "Incognito choices are not saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { rememberChoice = !rememberChoice }
                    ) {
                        Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                        Text("Remember decision for this site", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onResolve(true, rememberChoice && !prompt.isIncognito) },
                modifier = Modifier.testTag("permission_allow_button")
            ) { Text("Allow") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = { onResolve(false, rememberChoice && !prompt.isIncognito) },
                modifier = Modifier.testTag("permission_block_button")
            ) { Text("Block") }
        }
    )
}

@Composable
fun RendererCrashView(
    onReload: () -> Unit,
    onGoHome: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                Icons.Rounded.Warning,
                contentDescription = null,
                tint = NovaDanger,
                modifier = Modifier.size(56.dp)
            )
            Text("Tab renderer stopped", style = MaterialTheme.typography.headlineSmall)
            Text(
                "The web page process crashed or ran out of memory. Your other tabs remain safe.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onGoHome) { Text("Home") }
                Button(onClick = onReload) { Text("Reload tab") }
            }
        }
    }
}

@Composable
fun NetworkErrorBanner(
    errorText: String,
    failClosed: Boolean,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Outlined.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(52.dp)
            )
            Text("Page couldn't load", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (failClosed) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "Fail-closed protection active: Nova did not fall back to a direct connection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Button(onClick = onRetry) { Text("Try again") }
        }
    }
}

@Composable
fun AppLockOverlay(onUnlockClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaIndigoDeep)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.nova_app_logo),
                contentDescription = "Nova Browser logo",
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Text("Nova Browser Locked", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                "Authenticate with biometrics or your device screen lock to continue browsing.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onUnlockClick,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.testTag("app_unlock_button")
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Unlock")
            }
        }
    }
}

@Composable
fun SubScreenScaffoldHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            actions()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), thickness = 0.5.dp)
    }
}

// --- Turn 2 Browser Overlays & Security Dialogs ---

@Composable
fun ElementPickerBanner(
    canUndo: Boolean,
    onUndo: () -> Unit,
    onDone: () -> Unit
) {
    val strings = LocalNovaStrings.current
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Block, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = strings.elementPickerActive,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (canUndo) {
                IconButton(onClick = onUndo) {
                    Icon(Icons.Rounded.Undo, contentDescription = strings.undo, tint = MaterialTheme.colorScheme.primary)
                }
            }
            TextButton(onClick = onDone) { Text(strings.done) }
        }
    }
}

@Composable
fun AutoScrollBar(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onStop: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.SwipeDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("${"%.1f".format(speed)}x", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Slider(
                value = speed,
                onValueChange = onSpeedChange,
                valueRange = 0.5f..8.0f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            IconButton(onClick = onStop) {
                Icon(Icons.Rounded.Stop, contentDescription = "Stop auto scroll", tint = NovaDanger)
            }
        }
    }
}

@Composable
fun TranslationBanner(
    state: TranslationState,
    onShowOriginal: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalNovaStrings.current
    Surface(
        color = if (state.error != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.isTranslating) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = state.error ?: state.statusText.ifBlank { "Translated (${state.targetLang.uppercase()})" },
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (state.isTranslated && !state.isTranslating) {
                TextButton(onClick = onShowOriginal) { Text(strings.showOriginal) }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun HttpWarningDialog(
    state: HttpWarningState,
    onProceed: () -> Unit,
    onCancel: () -> Unit
) {
    val strings = LocalNovaStrings.current
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = NovaDanger) },
        title = { Text(strings.httpsOnlyWarningTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.host,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                )
                Text(strings.httpsOnlyWarningBody, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(onClick = onCancel) { Text(strings.goBackSafely) }
        },
        dismissButton = {
            OutlinedButton(onClick = onProceed) { Text(strings.proceedAnyway) }
        }
    )
}

@Composable
fun PasswordSavePromptDialog(
    prompt: PasswordPromptState,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalNovaStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(if (prompt.isUpdate) strings.updatePasswordTitle else strings.savePasswordTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(prompt.origin, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily))
                Text("User: ${prompt.username.ifBlank { "(no username)" }}", style = MaterialTheme.typography.bodyMedium)
                Text(strings.savePasswordBody, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = onSave) { Text(strings.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun PanicConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalNovaStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = NovaDanger) },
        title = { Text(strings.panicTitle) },
        text = { Text(strings.panicMessage) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = NovaDanger)
            ) { Text(strings.panicConfirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun ExitConfirmDialog(
    onClearAllDataAndExit: () -> Unit,
    onCloseOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalNovaStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = NovaDanger) },
        title = { Text(strings.exitTitle) },
        text = { Text(strings.exitBody) },
        confirmButton = {
            Button(
                onClick = onCloseOnly,
                modifier = Modifier.testTag("exit_close_only_button")
            ) {
                Text(strings.exitCloseOnly)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onClearAllDataAndExit,
                modifier = Modifier.testTag("exit_clear_all_button")
            ) {
                Text(strings.exitClearAllData, color = NovaDanger)
            }
        }
    )
}

@Composable
fun TamperBlockedScreen(
    title: String,
    reasons: List<String>,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = NovaDanger,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "$title blocked",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = "For your protection, access to encrypted data is disabled because this runtime failed integrity verification:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    reasons.forEach { reason ->
                        Text(
                            text = "• $reason",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
            Button(onClick = onBack) { Text("Back to browser") }
        }
    }
}

@Composable
fun RootWarningDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = NovaDanger) },
        title = { Text("Rooted device warning") },
        text = {
            Text(
                "Root indicators were detected on this device. Other apps with root access may be able to read app memory or screen content. You can continue using Nova Browser, but use extra caution with sensitive sites and stored credentials.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("I understand") }
        }
    )
}

