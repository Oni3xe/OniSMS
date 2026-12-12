package com.oni3xe.cybrsms.ui

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.Telephony
import android.view.View
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oni3xe.chromekit.ChamferShape
import com.oni3xe.chromekit.HudBackConfirmDialog
import com.oni3xe.chromekit.HudDock
import com.oni3xe.chromekit.HudDockAction
import com.oni3xe.chromekit.HudDockEnd
import com.oni3xe.chromekit.HudEmptyState
import com.oni3xe.chromekit.HudForm
import com.oni3xe.chromekit.HudFormRow
import com.oni3xe.chromekit.hudScrollbar
import com.oni3xe.chromekit.HudList
import com.oni3xe.chromekit.HudListRow
import com.oni3xe.chromekit.HudMoreItem
import com.oni3xe.chromekit.HudPaneNav
import com.oni3xe.chromekit.HudPaneScaffold
import com.oni3xe.chromekit.HudChamferButton
import com.oni3xe.chromekit.HudChamferIconButton
import androidx.compose.ui.geometry.Offset
import com.oni3xe.chromekit.HudBadge
import com.oni3xe.chromekit.HudNavTabs
import com.oni3xe.chromekit.HudRowTab
import com.oni3xe.chromekit.HudTextField
import com.oni3xe.chromekit.HudWindow
import com.oni3xe.chromekit.HudWindowButton
import com.oni3xe.chromekit.Tokens
import com.oni3xe.chromekit.rememberHudBackGuard
import com.oni3xe.chromekit.theme.ButtonSize
import com.oni3xe.chromekit.theme.ChromekitTheme
import com.oni3xe.chromekit.theme.ChromekitThemeState
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.chromekit.theme.LocalButtonSize
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.Conversations
import com.oni3xe.cybrsms.data.InboxTab
import com.oni3xe.cybrsms.data.InboxRules
import com.oni3xe.cybrsms.data.MmsBitmap
import com.oni3xe.cybrsms.data.RelativeTime
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.SmsSegments
import com.oni3xe.cybrsms.notify.NotifyPolicy
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The window already applies safe-drawing insets, including the navigation bar. */
internal val DockWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)

@Composable
fun SmsRoot(vm: SmsViewModel, onResumeRole: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshDefaultRole()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val theme = rememberSmsTheme()
    val view = LocalView.current
    SideEffect {
        applyTransparentSystemBars(view)
    }
    ChromekitTheme(theme) {
        HudWindow(
            modifier = Modifier.safeDrawingPadding().padding(8.dp),
            backdrop = { ThemeBackdrop(theme) },
        ) {
            ProvideHudGlitch { SmsScaffold(vm, onResumeRole, theme) }
        }
    }
}

private fun applyTransparentSystemBars(view: View) {
    val window: Window = (view.context as? Activity)?.window ?: return
    WindowInsetsControllerCompat(window, view).apply {
        isAppearanceLightStatusBars = false
        isAppearanceLightNavigationBars = false
    }
    if (Build.VERSION.SDK_INT >= 29) {
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
    }
}

@Composable
private fun SmsScaffold(vm: SmsViewModel, onResumeRole: () -> Unit, theme: ChromekitThemeState) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val draft by vm.draftImage.collectAsStateWithLifecycle()
    val viewer by vm.viewer.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingSave by remember { mutableStateOf<Pair<Long, String>?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { onResumeRole(); vm.reload() }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { vm.refreshDefaultRole(); vm.reload() }
    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { vm.reload() }
    val storageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pending = pendingSave
        pendingSave = null
        if (granted && pending != null) vm.save(pending.first, pending.second)
        else if (pending != null) vm.showError("STORAGE PERMISSION REQUIRED")
    }
    val notifyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    // Alerts only matter once OniSMS is the default app and receives messages. Ask once; a no keeps the app working.
    LaunchedEffect(ui.isDefault) {
        val prefs = context.getSharedPreferences("onisms_prefs", Context.MODE_PRIVATE)
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (NotifyPolicy.shouldPromptPermission(Build.VERSION.SDK_INT, granted, prefs.getBoolean("asked_notifications", false), ui.isDefault)) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.attach(uri)
    }
    val draftPreview by produceState<ImageBitmap?>(null, draft) {
        val bytes = draft
        value = if (bytes == null) null else withContext(Dispatchers.IO) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
    val viewerBitmap by produceState<ImageBitmap?>(null, viewer) {
        val bytes = viewer?.bytes
        value = if (bytes == null) null else withContext(Dispatchers.IO) {
            MmsBitmap.decodeUntouched(bytes)?.asImageBitmap()
        }
    }

    val requestSmsPermissions: () -> Unit = {
        // Only permissions that are missing and that the dialog can grant. See SmsAccess.
        val missing = vm.smsPermissionsToRequest()
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }
    val requestDefaultRole: () -> Unit = {
        val intent = defaultSmsRoleIntent(context)
        if (intent != null) roleLauncher.launch(intent) else {
            vm.refreshDefaultRole()
            onResumeRole()
        }
    }
    val onAttach: () -> Unit = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val savePart: (Long, String) -> Unit = { partId, mime ->
        if (Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSave = partId to mime
            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            vm.save(partId, mime)
        }
    }
    val dirty = composerDirty(ui, draft != null)
    // System Back on the panes (detail pages and menus handle their own first): Settings or another pane
    // goes home to Chats, Chats asks before leaving.
    var exitAsk by remember { mutableStateOf(false) }
    BackHandler(enabled = ui.screen == SmsScreen.Inbox && ui.menu == null && viewer == null && !exitAsk) {
        when (SmsNav.back(ui)) {
            is HudPaneNav.Back.To -> vm.setTab(InboxTab.All)
            HudPaneNav.Back.ConfirmExit -> exitAsk = true
            HudPaneNav.Back.Pop -> Unit
        }
    }
    val alertsOn = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    val onAlerts: () -> Unit = {
        val prefs = context.getSharedPreferences("onisms_prefs", Context.MODE_PRIVATE)
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean("asked_notifications", false)) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (ui.screen) {
            SmsScreen.Thread -> ThreadPage(
                vm, ui, draft != null, draftPreview, dirty, requestDefaultRole, onAttach,
            )
            SmsScreen.Compose -> NewMessagePage(
                vm, ui, draft != null, draftPreview, dirty, requestDefaultRole, onAttach,
            )
            SmsScreen.Inbox -> InboxScreen(vm, ui, theme, alertsOn, onAlerts, requestSmsPermissions, requestDefaultRole) {
                contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }
        val shown = viewerBitmap
        if (viewer != null && shown != null) {
            ImageViewer(
                bitmap = shown,
                onBack = vm::closeViewer,
                onSave = { savePart(viewer!!.partId, viewer!!.mime) },
            )
        }
        val menu = ui.menu
        if (menu != null && viewer == null) {
            MenuHost(menu, vm, savePart)
        }
        if (exitAsk) {
            ExitConfirm(onStay = { exitAsk = false }, onExit = { (context as? Activity)?.finish() })
        }
    }
}

@Composable
private fun MenuHost(
    menu: SmsMenu,
    vm: SmsViewModel,
    savePart: (Long, String) -> Unit,
) {
    val context = LocalContext.current
    BackHandler(onBack = vm::dismissMenu)
    SmsMenuOverlay(menu, onDismiss = vm::dismissMenu) {
        when (menu) {
            is SmsMenu.Conversation -> {
                MenuLabel(menu.label.uppercase())
                HudChamferButton(if (menu.pinned) "Unpin" else "Pin", onClick = { vm.pin(menu.threadId, !menu.pinned) })
                HudChamferButton(if (menu.archived) "Unarchive" else "Archive", onClick = { vm.archive(menu.threadId, !menu.archived) })
                HudChamferButton("Delete", onClick = { vm.askDeleteThread(menu.threadId, menu.label) })
                HudChamferButton("Back", onClick = vm::dismissMenu)
            }
            is SmsMenu.Message -> {
                MenuLabel(if (menu.message.hasImage()) "IMAGE" else "MESSAGE")
                if (menu.message.hasImage()) {
                    HudChamferButton("Save", onClick = { savePart(menu.message.partId, menu.message.mime) })
                } else if (menu.message.body.isNotEmpty()) {
                    HudChamferButton("Copy", onClick = {
                        val board = context.getSystemService(android.content.ClipboardManager::class.java)
                        board?.setPrimaryClip(android.content.ClipData.newPlainText("message", menu.message.body))
                        vm.dismissMenu()
                    })
                }
                HudChamferButton("Delete", onClick = { vm.askDeleteMessage(menu.message) })
                HudChamferButton("Back", onClick = vm::dismissMenu)
            }
            is SmsMenu.Confirm -> {
                MenuLabel(menu.title)
                Text(menu.body, style = CybrTheme.tokens.type.caption, color = CybrTheme.tokens.colors.textMuted)
                HudChamferButton("Back", onClick = vm::dismissMenu)
                HudChamferButton("Delete", filled = true, onClick = vm::confirmYes)
            }
        }
    }
}

@Composable
private fun InboxScreen(
    vm: SmsViewModel,
    ui: SmsUi,
    theme: ChromekitThemeState,
    alertsOn: Boolean,
    onAlerts: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefault: () -> Unit,
    onRequestContacts: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(ui.conversations) { System.currentTimeMillis() }
    val pinned = remember(ui.meta) {
        ui.meta.filterValues { it.pinned && !it.archived }.keys
    }
    InboxContent(
        ui = ui,
        pinned = pinned,
        now = now,
        zone = zone,
        onTab = vm::setTab,
        onQuery = vm::setQuery,
        onOpen = vm::openThread,
        onLongPress = vm::openConversationMenu,
        onCreate = { vm.openCompose() },
        onSettings = vm::openSettings,
        onRequestPermissions = onRequestPermissions,
        onRequestDefault = onRequestDefault,
        onRequestContacts = onRequestContacts,
        onDismissContacts = vm::dismissContacts,
        onDismissError = vm::dismissError,
        settings = { SmsSettingsPage(theme, Modifier.fillMaxSize(), alertsOn = alertsOn, onAlerts = onAlerts) },
    )
}

/**
 * Inbox: header, then the command strip (CHATS / PINNED / ARCHIVE) over a swipeable pager, and the deck bar
 * (active thread + Create + More) docked under every pane. Settings is the Chats pane's last sub-tab.
 */
@Composable
internal fun InboxContent(
    ui: SmsUi,
    pinned: Set<Long>,
    now: Long,
    zone: ZoneId,
    onTab: (InboxTab) -> Unit,
    onQuery: (String) -> Unit,
    onOpen: (Conversation) -> Unit,
    onLongPress: (Conversation) -> Unit,
    onCreate: () -> Unit,
    onSettings: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefault: () -> Unit,
    onRequestContacts: () -> Unit,
    onDismissContacts: () -> Unit,
    onDismissError: () -> Unit,
    settings: @Composable () -> Unit,
) {
    val status = when {
        !ui.hasRead -> "LOCKED"
        ui.isDefault -> "DEFAULT ${ui.visible.size}"
        else -> "${ui.visible.size}"
    }
    var moreOpen by remember { mutableStateOf(false) }
    val pane = SmsPane.of(ui.tab)
    val deck = remember(ui.conversations, ui.lastThreadId) { SmsDeck.pick(ui.conversations, ui.lastThreadId) }
    val deckLabel = deck.conversation?.let { Conversations.displayLabel(it.address, ui.names) }.orEmpty()
    val deckState = smsDeckState(deck, deckLabel, ui.hasContacts, onCreate, onMore = { moreOpen = true })
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            GlitchHeader("// MESSAGES") {
                if (status.isNotBlank()) GlitchStatus(status)
            }
            HudPaneScaffold(
                items = SmsPane.strip,
                selected = pane.ordinal,
                onSelect = { onTab(SmsPane.entries[it].tab) },
                modifier = Modifier.weight(1f).testTag("panes"),
                deckBar = deckState,
                onDeckOpen = { deck.conversation?.let(onOpen) ?: onCreate() },
            ) { page ->
                val p = SmsPane.entries[page]
                val other = remember(ui.conversations, ui.meta, ui.query, ui.names, p) {
                    Conversations.filter(InboxRules.filter(ui.conversations, p.tab, ui.meta), ui.query, ui.names)
                }
                val rows = if (p == pane) ui.visible else other
                Column(Modifier.fillMaxSize()) {
                    if (p == SmsPane.Chats) {
                        ChatsSubTabs(
                            settingsSelected = ui.settingsOpen,
                            onThreads = { onTab(InboxTab.All) },
                            onSettings = onSettings,
                            modifier = Modifier.testTag("tabs").fillMaxWidth().padding(horizontal = Tokens.Layout.ACTION_GUTTER_DP.dp),
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (p == SmsPane.Chats && ui.settingsOpen) {
                            settings()
                        } else {
                            InboxBody(
                                ui, rows, p.tab, p == SmsPane.Chats, pinned, now, zone, onQuery, onOpen, onLongPress,
                                onRequestPermissions, onRequestDefault, onRequestContacts,
                                onDismissContacts, onDismissError,
                            )
                        }
                    }
                }
            }
        }
        if (moreOpen) {
            PaneMoreMenu(
                inboxMoreItems(ui, onRequestPermissions, onRequestDefault, onRequestContacts, onDismissContacts),
                onDismiss = { moreOpen = false },
            )
        }
    }
}

/** The Chats pane's sub-tabs: the thread list, then Settings at the far right (Settings is never a strip segment). */
@Composable
internal fun ChatsSubTabs(settingsSelected: Boolean, onThreads: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    HudNavTabs(
        tabs = listOf(HudRowTab(label = "Threads", fullName = "Threads", selected = !settingsSelected, onClick = onThreads)),
        settingsSelected = settingsSelected,
        onSettings = onSettings,
        modifier = modifier,
    )
}

/**
 * Overflow commands behind the deck bar's More (they were the dock's More). Grant, the default-SMS role,
 * and contact photos appear only while they still do something. When all three are already done
 * the spec still puts More on the dock, and the kit menu needs one item, so Set default stays and
 * runs the existing role request (the system dialog stays closed when the role is already held).
 */
internal fun inboxMoreItems(
    ui: SmsUi,
    onGrant: () -> Unit,
    onSetDefault: () -> Unit,
    onContacts: () -> Unit,
    onDismissContacts: () -> Unit,
): List<HudMoreItem> {
    val items = buildList {
        if (!ui.hasRead) add(HudMoreItem("Grant", onGrant))
        if (!ui.isDefault) add(HudMoreItem("Set default", onSetDefault))
        if (!ui.hasContacts) add(HudMoreItem("Contact photos", onContacts))
        if (ui.askContacts) add(HudMoreItem("Not now", onDismissContacts))
    }
    return items.ifEmpty { listOf(HudMoreItem("Set default", onSetDefault)) }
}

@Composable
private fun InboxBody(
    ui: SmsUi,
    rows: List<Conversation>,
    tab: InboxTab,
    banners: Boolean,
    pinned: Set<Long>,
    now: Long,
    zone: ZoneId,
    onQuery: (String) -> Unit,
    onOpen: (Conversation) -> Unit,
    onLongPress: (Conversation) -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefault: () -> Unit,
    onRequestContacts: () -> Unit,
    onDismissContacts: () -> Unit,
    onDismissError: () -> Unit,
) {
    val t = CybrTheme.tokens
    Column(Modifier.fillMaxSize()) {
        val error = ui.error
        if (error != null) SmsError(error, onDismissError)
        if (!banners) {
            Unit
        } else if (!ui.hasRead) {
            PermissionBanner(
                title = "READ_SMS REQUIRED",
                body = "Grant SMS access to browse, send, and receive. MMS needs the default SMS role.",
                action = "Grant",
                onAction = onRequestPermissions,
            )
        } else if (!ui.isDefault) {
            PermissionBanner(
                title = "NOT DEFAULT SMS APP",
                body = "Browse works now. Set OniSMS as the default SMS app to receive and record sent messages.",
                action = "Set default",
                onAction = onRequestDefault,
            )
        }
        if (banners && ui.askContacts) {
            PermissionBanner(
                title = "CONTACT PHOTOS",
                body = "Optional. Read-only, used for names and photos. Deny and each address shows [ X ].",
                action = "Allow",
                onAction = onRequestContacts,
                alt = "Not now",
                onAlt = onDismissContacts,
            )
        }
        HudTextField(
            value = ui.query,
            onValueChange = onQuery,
            label = "Search",
            placeholder = "NUMBER OR TEXT",
            modifier = Modifier.fillMaxWidth().padding(horizontal = t.spacing.gutter),
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = t.spacing.m)) {
            when {
                !ui.hasRead -> HudEmptyState("// GRANT READ_SMS")
                !ui.loaded && rows.isEmpty() -> Unit
                rows.isEmpty() -> HudEmptyState(emptyTab(ui.query, tab))
                else -> ConversationList(
                    rows = rows,
                    names = ui.names,
                    pinned = pinned,
                    allowContacts = ui.hasContacts,
                    now = now,
                    zone = zone,
                    onOpen = onOpen,
                    onLongPress = onLongPress,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Short tab faces. The full name is the accessibility name. Four tabs total, so Settings stays labelled. */
internal fun InboxTab.tabLabel(): String = when (this) {
    InboxTab.Favorites -> "Fav"
    InboxTab.All -> "All"
    InboxTab.Archive -> "Arc"
}

internal fun InboxTab.tabName(): String = when (this) {
    InboxTab.Favorites -> "Favorites"
    InboxTab.All -> "All"
    InboxTab.Archive -> "Archive"
}

@Composable
internal fun DetailBackDock(dirty: Boolean, onBack: () -> Unit, tag: String = "dock") {
    val guard = rememberHudBackGuard(dirty, onBack)
    Box(Modifier.testTag(tag)) {
        HudDock(end = HudDockEnd.Back(guard), windowInsets = DockWindowInsets)
    }
}

@Composable
internal fun SaveBackDock(onSave: () -> Unit, onBack: () -> Unit, tag: String = "viewer-dock") {
    val colors = CybrTheme.tokens.colors
    val guard = rememberHudBackGuard(dirty = false, onBack = onBack)
    Box(Modifier.testTag(tag)) {
        HudDock(
            end = HudDockEnd.Back(guard),
            primary = HudDockAction("Save", colors.green, onSave),
            windowInsets = DockWindowInsets,
        )
    }
}

private fun emptyTab(query: String, tab: InboxTab): String = when {
    query.isNotBlank() -> "// NO MATCH"
    tab == InboxTab.Favorites -> "// NO FAVORITES"
    tab == InboxTab.Archive -> "// NO ARCHIVE"
    else -> "// NO THREADS"
}

@Composable
internal fun ConversationList(
    rows: List<Conversation>,
    names: Map<String, String>,
    pinned: Set<Long>,
    allowContacts: Boolean,
    now: Long,
    zone: ZoneId,
    onOpen: (Conversation) -> Unit,
    onLongPress: (Conversation) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    HudList(
        items = rows,
        modifier = modifier.testTag("conversation-list"),
        key = { it.threadId },
        state = listState,
        scrollbar = true,
    ) { row ->
        ConversationRow(
            conversation = row,
            label = Conversations.displayLabel(row.address, names),
            stamp = RelativeTime.format(row.date, now, zone),
            pinned = row.threadId in pinned,
            allowContacts = allowContacts,
            onOpen = onOpen,
            onLongPress = onLongPress,
        )
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    label: String,
    stamp: String,
    pinned: Boolean,
    allowContacts: Boolean,
    onOpen: (Conversation) -> Unit,
    onLongPress: (Conversation) -> Unit,
) {
    val t = CybrTheme.tokens
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val avatar = 40.dp
        val trailing = 132.dp
        val textDp = maxWidth - avatar - (Tokens.Space.GUTTER.dp * 2) - Tokens.Space.S12.dp - trailing - Tokens.Space.S12.dp
        val textPx = with(density) { textDp.coerceAtLeast(48.dp).toPx() }
        val title = ellipsize(label, textPx, measurer, t.type.body)
        HudListRow(
            title = title,
            subtitle = conversation.snippet,
            subtitleEllipsis = true,
            modifier = Modifier.testTag("conversation-${conversation.threadId}"),
            leading = { HoloAvatar(conversation.address, allowContacts, edge = avatar) },
            onLongClick = { onLongPress(conversation) },
            onClick = { onOpen(conversation) },
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(t.spacing.s),
                ) {
                    if (pinned) HudBadge("PIN", t.colors.gold)
                    Text(stamp, style = t.type.data, color = t.colors.cyan, maxLines = 1, softWrap = false)
                    if (conversation.unreadCount > 0) UnreadBadge(conversation.unreadCount)
                }
            },
        )
    }
}

/** One-line title. The subtitle ellipsis is drawn by [HudListRow]. Short strings are unchanged. */
internal fun ellipsize(text: String, maxWidthPx: Float, measurer: androidx.compose.ui.text.TextMeasurer, style: TextStyle): String {
    val flat = text.trim().replace(PREVIEW_SPACE, " ")
    if (flat.isEmpty() || maxWidthPx <= 0f) return flat
    if (measurer.measure(flat, style, maxLines = 1, softWrap = false).size.width <= maxWidthPx) return flat
    val mark = "…"
    var lo = 0
    var hi = flat.length
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        val candidate = flat.take(mid).trimEnd() + mark
        val width = measurer.measure(candidate, style, maxLines = 1, softWrap = false).size.width
        if (width <= maxWidthPx) lo = mid else hi = mid - 1
    }
    return if (lo == 0) mark else flat.take(lo).trimEnd() + mark
}

private val PREVIEW_SPACE = Regex("\\s+")

/** Unread count, as a kit badge. A fixed height, so a row does not grow when it appears. */
@Composable
private fun UnreadBadge(count: Int) {
    HudBadge(count.toString(), CybrTheme.tokens.colors.cyan, Modifier.heightIn(min = 22.dp).widthIn(min = 22.dp))
}

@Composable
private fun ThreadPage(
    vm: SmsViewModel,
    ui: SmsUi,
    hasImage: Boolean,
    preview: ImageBitmap?,
    dirty: Boolean,
    onRequestDefault: () -> Unit,
    onAttach: () -> Unit,
) {
    ThreadScreen(
        label = Conversations.displayLabel(ui.threadAddress, ui.names),
        address = ui.threadAddress,
        allowContacts = ui.hasContacts,
        messages = ui.threadMessages,
        isDefault = ui.isDefault,
        error = ui.error,
        dirty = dirty,
        onBack = vm::closeThread,
        onDismissError = vm::dismissError,
        onRequestDefault = onRequestDefault,
        onOpen = vm::openViewer,
        onLongPress = vm::openMessageMenu,
        onRetry = vm::retry,
        loadPart = vm::partBytes,
        hasMore = ui.threadHasMore,
        onNearTop = vm::loadOlder,
        body = ui.draftBody,
        onBody = vm::editDraftBody,
        onSend = vm::send,
        onAttach = onAttach,
        onClear = vm::clearAttachment,
        sendEnabled = ui.hasSend && ui.threadAddress.isNotBlank(),
        hasImage = hasImage,
        preview = preview,
    )
}

/** Thread detail. No dock: Back is the system back gesture (it asks before dropping an unsent draft).
 *  Send and attach stay on the message bar. */
@Composable
internal fun ThreadScreen(
    label: String,
    address: String,
    allowContacts: Boolean,
    messages: List<SmsMessage>,
    isDefault: Boolean,
    error: String?,
    dirty: Boolean,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onRequestDefault: () -> Unit,
    onOpen: (SmsMessage) -> Unit,
    onLongPress: (SmsMessage) -> Unit,
    onRetry: (SmsMessage) -> Unit,
    loadPart: suspend (Long) -> ByteArray?,
    hasMore: Boolean = false,
    onNearTop: () -> Unit = {},
    body: String,
    onBody: (String) -> Unit,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onClear: () -> Unit,
    sendEnabled: Boolean,
    hasImage: Boolean,
    preview: ImageBitmap?,
) {
    val backGuard = rememberHudBackGuard(dirty, onBack)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            ThreadTranscript(
                label = label,
                address = address,
                allowContacts = allowContacts,
                messages = messages,
                isDefault = isDefault,
                error = error,
                onDismissError = onDismissError,
                onRequestDefault = onRequestDefault,
                onOpen = onOpen,
                onLongPress = onLongPress,
                onRetry = onRetry,
                loadPart = loadPart,
                hasMore = hasMore,
                onNearTop = onNearTop,
                onBack = backGuard::request,
                bottom = {
                    ComposeBar(body, onBody, onSend, onAttach, onClear, sendEnabled, hasImage, preview)
                },
            )
        }
    }
    HudBackConfirmDialog(backGuard)
}

/**
 * Thread column: title rule, contact header, rule, clipped message list, rule, then the compose bar.
 * The conversation screen has no dock (removed Dec 2, 2026 at Oni3xe's request).
 */
@Composable
internal fun ThreadTranscript(
    label: String,
    address: String,
    allowContacts: Boolean,
    messages: List<SmsMessage>,
    isDefault: Boolean,
    error: String?,
    onDismissError: () -> Unit,
    onRequestDefault: () -> Unit,
    onOpen: (SmsMessage) -> Unit,
    onLongPress: (SmsMessage) -> Unit,
    onRetry: (SmsMessage) -> Unit,
    loadPart: suspend (Long) -> ByteArray?,
    hasMore: Boolean = false,
    onNearTop: () -> Unit = {},
    onBack: () -> Unit = {},
    bottom: @Composable () -> Unit,
) {
    val t = CybrTheme.tokens
    val listState = rememberLazyListState()
    val now = remember(messages.lastOrNull()?.stableKey, messages.size) { System.currentTimeMillis() }
    var armed by remember(address) { mutableStateOf(false) }
    val tailKey = messages.lastOrNull()?.stableKey
    LaunchedEffect(tailKey, address) {
        if (messages.isNotEmpty()) {
            val extra = if (hasMore) 1 else 0
            listState.scrollToItem(messages.lastIndex + extra)
        }
        armed = true
    }
    Column(Modifier.fillMaxSize()) {
        // One top bar for the conversation: contact name, number, close. No breadcrumb, no strip, no deck bar.
        ThreadTopBar(label, address, allowContacts, onBack)
        Column(Modifier.weight(1f).fillMaxWidth()) {
            if (error != null) SmsError(error, onDismissError)
            if (!isDefault) {
                PermissionBanner(
                    title = "NOT DEFAULT SMS APP",
                    body = "Messages send, but only the default app can write them to the sent box.",
                    action = "Set default",
                    onAction = onRequestDefault,
                )
            }
            ThreadRule()
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                if (messages.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(t.spacing.gutter)) {
                        HudEmptyState("// NO MESSAGES")
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .hudScrollbar(listState)
                            .padding(horizontal = t.spacing.gutter, vertical = t.spacing.m),
                        verticalArrangement = Arrangement.spacedBy(t.spacing.m),
                    ) {
                        if (hasMore) {
                            item(key = "thread-older", contentType = "older") {
                                val oldest = messages.firstOrNull()?.stableKey
                                if (armed) {
                                    LaunchedEffect(oldest) { onNearTop() }
                                }
                            }
                        }
                        items(
                            items = messages,
                            key = { it.stableKey },
                            contentType = { it.contentType },
                        ) { message ->
                            MessageBubble(
                                message = message,
                                now = now,
                                onOpen = onOpen,
                                onLongPress = onLongPress,
                                onRetry = onRetry,
                                loadPart = loadPart,
                            )
                        }
                    }
                }
            }
            ThreadRule()
        }
        // The only bottom element: the composer. The window pads safe drawing and resizes for the IME (adjustResize).
        Box(
            Modifier
                .fillMaxWidth()
                .testTag("composer")
                .padding(start = t.spacing.gutter, end = t.spacing.gutter, top = t.spacing.m, bottom = t.spacing.l),
        ) { bottom() }
    }
}

/** The conversation's single top bar: avatar, contact name, number as the subline, and a close button. */
@Composable
internal fun ThreadTopBar(label: String, address: String, allowContacts: Boolean, onClose: () -> Unit) {
    val t = CybrTheme.tokens
    Column(Modifier.fillMaxWidth().testTag("thread-top-bar")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = t.spacing.gutter, vertical = t.spacing.s),
            horizontalArrangement = Arrangement.spacedBy(t.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HoloAvatar(address, allowContacts, edge = 36.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label.uppercase(), style = t.type.label, color = t.colors.red, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (address.isNotBlank() && address != label) {
                    Text(address, style = t.type.data, color = t.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            HudChamferIconButton(
                contentDescription = "Close",
                size = androidx.compose.ui.unit.DpSize(40.dp, 40.dp),
                onClick = onClose,
            ) { c ->
                val s = size.minDimension * 0.34f
                val w = 2.dp.toPx()
                val cx = size.width / 2
                val cy = size.height / 2
                drawLine(c, Offset(cx - s / 2, cy - s / 2), Offset(cx + s / 2, cy + s / 2), w)
                drawLine(c, Offset(cx - s / 2, cy + s / 2), Offset(cx + s / 2, cy - s / 2), w)
            }
        }
        ThreadRule()
    }
}

@Composable
private fun NewMessagePage(
    vm: SmsViewModel,
    ui: SmsUi,
    hasImage: Boolean,
    preview: ImageBitmap?,
    dirty: Boolean,
    onRequestDefault: () -> Unit,
    onAttach: () -> Unit,
) {
    NewMessageContent(
        ui = ui,
        hasImage = hasImage,
        preview = preview,
        dirty = dirty,
        onAddress = vm::editDraftAddress,
        onBody = vm::editDraftBody,
        onSend = vm::send,
        onAttach = onAttach,
        onClear = vm::clearAttachment,
        onBack = vm::closeCompose,
        onDismissError = vm::dismissError,
        onRequestDefault = onRequestDefault,
    )
}

/** New message. Recipient is a form. Send and attach stay on the message bar. Dock is [ BACK ]. */
@Composable
internal fun NewMessageContent(
    ui: SmsUi,
    hasImage: Boolean,
    preview: ImageBitmap?,
    dirty: Boolean,
    onAddress: (String) -> Unit,
    onBody: (String) -> Unit,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onRequestDefault: () -> Unit,
) {
    val t = CybrTheme.tokens
    Column(Modifier.fillMaxSize()) {
        GlitchHeader("// NEW MESSAGE") {
            if (ui.isDefault) GlitchStatus("DEFAULT")
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = t.spacing.gutter, vertical = t.spacing.m),
            verticalArrangement = Arrangement.spacedBy(t.spacing.m),
        ) {
            val error = ui.error
            if (error != null) SmsError(error, onDismissError)
            if (!ui.isDefault) {
                PermissionBanner(
                    title = "NOT DEFAULT SMS APP",
                    body = "Set OniSMS as the default SMS app to record sent and incoming messages.",
                    action = "Set default",
                    onAction = onRequestDefault,
                )
            }
            HudForm(Modifier.testTag("compose-form")) {
                HudFormRow("To") {
                    HudTextField(
                        value = ui.draftAddress,
                        onValueChange = onAddress,
                        placeholder = "NUMBER",
                        modifier = Modifier.fillMaxWidth().testTag("field-to"),
                    )
                }
            }
        }
        Box(Modifier.padding(horizontal = t.spacing.gutter, vertical = t.spacing.s)) {
            ComposeBar(
                body = ui.draftBody,
                onBodyChange = onBody,
                onSend = onSend,
                onAttach = onAttach,
                onClear = onClear,
                enabled = ui.hasSend && ui.draftAddress.isNotBlank(),
                hasImage = hasImage,
                preview = preview,
            )
        }
        DetailBackDock(dirty, onBack)
    }
}

@Composable
internal fun ComposeBar(
    body: String,
    onBodyChange: (String) -> Unit,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onClear: () -> Unit,
    enabled: Boolean,
    hasImage: Boolean,
    preview: ImageBitmap?,
) {
    val t = CybrTheme.tokens
    val segments = SmsSegments.segmentCount(body)
    Column(verticalArrangement = Arrangement.spacedBy(t.spacing.s)) {
        if (preview != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(t.spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    preview,
                    contentDescription = "Attachment",
                    modifier = Modifier.size(48.dp).clip(ChamferShape()),
                    contentScale = ContentScale.Crop,
                )
                HudChamferButton("Clear", onClick = onClear)
            }
        }
        SmsBodyField(value = body, onValueChange = onBodyChange, modifier = Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(t.spacing.m, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!hasImage && segments > 1) {
                Text(
                    "$segments SMS",
                    style = t.type.data,
                    color = t.colors.cyan,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            HudChamferButton("Attach", onClick = onAttach)
            HudChamferButton(
                "Send",
                filled = true,
                onClick = onSend,
                enabled = enabled && (body.isNotBlank() || hasImage),
            )
        }
    }
}

@Composable
private fun PermissionBanner(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    alt: String? = null,
    onAlt: (() -> Unit)? = null,
) {
    val t = CybrTheme.tokens
    NoticeSlot(
        accent = t.colors.gold,
        modifier = Modifier.padding(horizontal = t.spacing.gutter, vertical = t.spacing.s),
        end = {
            androidx.compose.runtime.CompositionLocalProvider(LocalButtonSize provides ButtonSize.Compact) {
                Column(verticalArrangement = Arrangement.spacedBy(t.spacing.s)) {
                    HudChamferButton(action, onClick = onAction)
                    if (alt != null && onAlt != null) HudChamferButton(alt, onClick = onAlt)
                }
            }
        },
    ) {
        Text(title, style = t.type.label, color = t.colors.red, maxLines = 1, softWrap = false)
        Text(body, style = t.type.caption, color = t.colors.textMuted, maxLines = 4)
    }
}

internal fun defaultSmsRoleIntent(context: android.content.Context): Intent? {
    return if (Build.VERSION.SDK_INT >= 29) {
        val manager = context.getSystemService(RoleManager::class.java) ?: return null
        if (!manager.isRoleAvailable(RoleManager.ROLE_SMS) || manager.isRoleHeld(RoleManager.ROLE_SMS)) {
            null
        } else {
            manager.createRequestRoleIntent(RoleManager.ROLE_SMS)
        }
    } else {
        Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(
            Telephony.Sms.Intents.EXTRA_PACKAGE_NAME,
            context.packageName,
        )
    }
}
