package com.oni3xe.cybrsms.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.oni3xe.cybrsms.data.CachedInbox
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.ConversationCache
import com.oni3xe.cybrsms.data.ConversationMeta
import com.oni3xe.cybrsms.data.ConversationMetaStore
import com.oni3xe.cybrsms.data.Conversations
import com.oni3xe.cybrsms.data.InboxRules
import com.oni3xe.cybrsms.data.InboxTab
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.NameLookup
import com.oni3xe.cybrsms.data.PhoneNumbers
import com.oni3xe.cybrsms.data.OutgoingReconcile
import com.oni3xe.cybrsms.data.PendingSend
import com.oni3xe.cybrsms.data.SmsCompose
import com.oni3xe.cybrsms.data.SmsInboxEvents
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.SmsRepository
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_OUTBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.data.ThreadWindow
import com.oni3xe.cybrsms.sms.SmsAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SmsScreen { Inbox, Thread, Compose }

sealed class SmsMenu {
    data class Conversation(
        val threadId: Long,
        val label: String,
        val pinned: Boolean,
        val archived: Boolean,
    ) : SmsMenu()

    data class Message(val message: SmsMessage) : SmsMenu()

    data class Confirm(val title: String, val body: String, val action: ConfirmAction) : SmsMenu()
}

sealed class ConfirmAction {
    data class DeleteThread(val threadId: Long) : ConfirmAction()
    data class DeleteMessage(val message: SmsMessage) : ConfirmAction()
}

data class SmsUi(
    val screen: SmsScreen = SmsScreen.Inbox,
    val hasRead: Boolean = false,
    val hasSend: Boolean = false,
    val hasContacts: Boolean = false,
    val askContacts: Boolean = false,
    val isDefault: Boolean = false,
    val tab: InboxTab = InboxTab.All,
    val query: String = "",
    val conversations: List<Conversation> = emptyList(),
    val visible: List<Conversation> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val meta: Map<Long, ConversationMeta> = emptyMap(),
    val threadId: Long = 0L,
    val threadAddress: String = "",
    val threadMessages: List<SmsMessage> = emptyList(),
    val threadHasMore: Boolean = false,
    val draftAddress: String = "",
    val draftBody: String = "",
    /** Address and body as loaded or last cleared. A search query is not an edit. */
    val draftBaselineAddress: String = "",
    val draftBaselineBody: String = "",
    val settingsOpen: Boolean = false,
    /** The thread last opened; the deck bar keeps it one tap away from every pane. */
    val lastThreadId: Long = 0L,
    val menu: SmsMenu? = null,
    val error: String? = null,
    /** False until the first inbox list (cached or from the provider) is in; the empty-inbox text waits for it. */
    val loaded: Boolean = true,
)

/**
 * Unsaved composer state. The inbox search box is not an edit. An attachment is always an edit:
 * opening a thread or a new message starts with no image.
 */
internal fun composerDirty(ui: SmsUi, hasImage: Boolean): Boolean = when (ui.screen) {
    SmsScreen.Compose -> ui.draftAddress != ui.draftBaselineAddress ||
        ui.draftBody != ui.draftBaselineBody ||
        hasImage
    SmsScreen.Thread -> ui.draftBody.isNotEmpty() || hasImage
    SmsScreen.Inbox -> false
}

data class Viewer(val partId: Long, val mime: String, val bytes: ByteArray)

class SmsViewModel(
    private val repository: SmsRepository,
    private val metaStore: ConversationMetaStore,
    private val cache: ConversationCache? = null,
) : ViewModel() {
    private val _ui = MutableStateFlow(SmsUi(loaded = false))
    val ui: StateFlow<SmsUi> = _ui.asStateFlow()

    private val _draftImage = MutableStateFlow<ByteArray?>(null)
    val draftImage: StateFlow<ByteArray?> = _draftImage.asStateFlow()

    private val _viewer = MutableStateFlow<Viewer?>(null)
    val viewer: StateFlow<Viewer?> = _viewer.asStateFlow()

    private var all = emptyList<SmsMessage>()
    private var pending = emptyList<PendingSend>()
    private var aliases = emptyMap<String, String>()
    private val pendingImages = HashMap<String, ByteArray>()
    private var providerReadable: Boolean? = null
    private var threadLimit = ThreadWindow.PAGE
    private var generation = 0
    private var nextLocalId = -1L
    private var refreshing = false
    private var refreshAgain = false

    init {
        repository.observe { reload() }
        viewModelScope.launch {
            SmsInboxEvents.events.collect { reload() }
        }
        showCachedInbox()
        reload()
    }

    /** Draws the last saved inbox list while the provider is still being read. */
    private fun showCachedInbox() {
        val store = cache ?: return
        if (!repository.hasReadPermission() && !repository.isDefaultSmsApp()) return
        viewModelScope.launch {
            val (cached, meta) = withContext(Dispatchers.IO) { store.load() to metaStore.snapshot() }
            if (cached == null || cached.conversations.isEmpty()) return@launch
            _ui.update { state ->
                if (state.loaded) return@update state
                state.copy(
                    conversations = cached.conversations,
                    visible = applyTab(cached.conversations, state.tab, meta, state.query, cached.names),
                    names = cached.names,
                    meta = meta,
                    loaded = true,
                )
            }
        }
    }

    override fun onCleared() {
        repository.stopObserving()
    }

    fun reload() {
        publishAccess()
        startRefresh()
    }

    /** Resume: the provider is already being read when the app has just started, so do not read it twice. */
    fun reloadOnResume() {
        publishAccess()
        if (!refreshing) startRefresh()
    }

    /** One provider read at a time; changes that arrive during a read trigger one more read after it. */
    private fun startRefresh() {
        if (refreshing) {
            refreshAgain = true
            return
        }
        refreshing = true
        viewModelScope.launch {
            try {
                do {
                    refreshAgain = false
                    refresh()
                } while (refreshAgain)
            } finally {
                refreshing = false
            }
        }
    }

    /** Re-reads the SMS role and the runtime permission bits before the inbox query finishes. */
    fun refreshDefaultRole() {
        publishAccess()
    }

    /** Permissions the Grant action may request. Empty means the dialog must not open. */
    fun smsPermissionsToRequest(): List<String> =
        SmsAccess.missingRuntime(repository.hasReadPermission(), repository.hasSendPermission())

    private fun publishAccess() {
        val read = repository.hasReadPermission()
        val send = repository.hasSendPermission()
        val role = repository.isDefaultSmsApp()
        _ui.update {
            it.copy(
                hasRead = SmsAccess.readAccess(read, role, providerReadable),
                hasSend = send,
                isDefault = role,
            )
        }
    }

    private suspend fun refresh() {
        val gen = ++generation
        val snapshot = withContext(Dispatchers.IO) {
            val loaded = repository.loadMessages()
            val conversations = Conversations.group(loaded.messages)
            val meta = metaStore.snapshot()
            val dismissed = metaStore.contactsDismissed()
            Refresh(loaded.messages, loaded.readable, conversations, meta, dismissed)
        }
        if (gen != generation) return
        providerReadable = snapshot.readable
        val merged = OutgoingReconcile.merge(snapshot.messages, pending, aliases)
        pending = merged.pending
        aliases = merged.aliases
        all = merged.provider
        val dropped = pendingImages.keys.filter { key -> pending.none { it.clientKey == key } }
        for (key in dropped) pendingImages.remove(key)
        val read = repository.hasReadPermission()
        val send = repository.hasSendPermission()
        val role = repository.isDefaultSmsApp()
        // The list goes up now with the names already known (cached or from the last read);
        // the contact lookups below only refine them.
        _ui.update { state ->
            val visible = applyTab(snapshot.conversations, state.tab, snapshot.meta, state.query, state.names)
            val thread = threadSlice(state.threadId, state.threadAddress, state.screen == SmsScreen.Thread)
            state.copy(
                hasRead = SmsAccess.readAccess(read, role, providerReadable),
                hasSend = send,
                hasContacts = repository.hasContactsPermission(),
                askContacts = read && !repository.hasContactsPermission() && !snapshot.contactsDismissed,
                isDefault = role,
                conversations = snapshot.conversations,
                visible = visible,
                meta = snapshot.meta,
                threadId = thread.id,
                threadAddress = thread.address,
                threadMessages = thread.messages,
                threadHasMore = thread.hasMore,
                loaded = true,
            )
        }
        val names = withContext(Dispatchers.IO) {
            NameLookup.resolve(snapshot.conversations.map { it.address }, repository::resolveDisplayNames)
        }
        if (gen != generation) return
        _ui.update { state ->
            if (state.names == names) state
            else state.copy(
                names = names,
                visible = applyTab(state.conversations, state.tab, state.meta, state.query, names),
            )
        }
        val store = cache ?: return
        withContext(Dispatchers.IO) {
            if (snapshot.readable) store.save(CachedInbox(snapshot.conversations, names)) else store.clear()
        }
    }

    private fun threadSlice(threadId: Long, address: String, open: Boolean): ThreadSlice {
        if (!open && threadId <= 0L) return ThreadSlice(threadId, address, emptyList(), false)
        var id = threadId
        if (id <= 0L && address.isNotBlank()) {
            val found = all.firstOrNull { it.threadId > 0L && PhoneNumbers.sameAddress(it.address, address) }
            if (found != null) id = found.threadId
        }
        if (id > 0L) {
            pending = pending.map { item ->
                if (item.threadId <= 0L && PhoneNumbers.sameAddress(item.address, address)) item.copy(threadId = id) else item
            }
        }
        val sorted = OutgoingReconcile.threadSorted(all, pending, id, address)
        val shown = ThreadWindow.slice(sorted, threadLimit)
        return ThreadSlice(id, address, shown, shown.size < sorted.size)
    }

    private fun republishThread() {
        _ui.update { state ->
            if (state.screen != SmsScreen.Thread) return@update state
            val thread = threadSlice(state.threadId, state.threadAddress, open = true)
            state.copy(
                threadId = thread.id,
                threadMessages = thread.messages,
                threadHasMore = thread.hasMore,
            )
        }
    }

    fun setTab(tab: InboxTab) {
        _ui.update { state ->
            state.copy(
                tab = tab,
                settingsOpen = false,
                visible = applyTab(state.conversations, tab, state.meta, state.query, state.names),
            )
        }
    }

    fun setQuery(query: String) {
        _ui.update { state ->
            state.copy(query = query, visible = applyTab(state.conversations, state.tab, state.meta, query, state.names))
        }
    }

    /** Settings is the Chats pane's last sub-tab, so opening it also selects that pane. */
    fun openSettings() {
        _ui.update { state ->
            state.copy(
                settingsOpen = true,
                menu = null,
                tab = InboxTab.All,
                visible = applyTab(state.conversations, InboxTab.All, state.meta, state.query, state.names),
            )
        }
    }

    fun openCompose(prefill: SmsCompose? = null) {
        _draftImage.value = null
        val address = prefill?.address.orEmpty()
        val body = prefill?.body.orEmpty()
        _ui.update {
            it.copy(
                screen = SmsScreen.Compose,
                draftAddress = address,
                draftBody = body,
                draftBaselineAddress = address,
                draftBaselineBody = body,
                settingsOpen = false,
                menu = null,
                error = null,
            )
        }
    }

    fun closeCompose() {
        _draftImage.value = null
        _ui.update {
            it.copy(
                screen = SmsScreen.Inbox,
                draftAddress = "",
                draftBody = "",
                draftBaselineAddress = "",
                draftBaselineBody = "",
                error = null,
            )
        }
    }

    fun openThread(conversation: Conversation) {
        threadLimit = ThreadWindow.PAGE
        _draftImage.value = null
        val sorted = OutgoingReconcile.threadSorted(all, pending, conversation.threadId, conversation.address)
        val shown = ThreadWindow.slice(sorted, threadLimit)
        _ui.update {
            it.copy(
                screen = SmsScreen.Thread,
                lastThreadId = conversation.threadId,
                threadId = conversation.threadId,
                threadAddress = conversation.address,
                threadMessages = shown,
                threadHasMore = shown.size < sorted.size,
                draftBody = "",
                draftBaselineAddress = "",
                draftBaselineBody = "",
                settingsOpen = false,
                menu = null,
                error = null,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { repository.markThreadRead(conversation.threadId) }
    }

    /** Notification tap. The thread may not be in the loaded list yet on a cold start; the next refresh fills it. */
    fun openFromNotification(threadId: Long, address: String) {
        val conversations = _ui.value.conversations
        val known = conversations.firstOrNull { threadId > 0L && it.threadId == threadId }
            ?: conversations.firstOrNull { address.isNotBlank() && PhoneNumbers.sameAddress(it.address, address) }
        openThread(known ?: Conversation(threadId, address, "", 0L, 0, 0))
    }

    fun closeThread() {
        _draftImage.value = null
        threadLimit = ThreadWindow.PAGE
        _ui.update {
            it.copy(
                screen = SmsScreen.Inbox,
                threadId = 0L,
                threadAddress = "",
                threadMessages = emptyList(),
                threadHasMore = false,
                draftBody = "",
                draftBaselineAddress = "",
                draftBaselineBody = "",
                error = null,
            )
        }
        reload()
    }

    fun loadOlder() {
        val state = _ui.value
        if (state.screen != SmsScreen.Thread) return
        val sorted = OutgoingReconcile.threadSorted(all, pending, state.threadId, state.threadAddress)
        if (threadLimit >= sorted.size) return
        threadLimit = (threadLimit + ThreadWindow.PAGE).coerceAtMost(sorted.size)
        val shown = ThreadWindow.slice(sorted, threadLimit)
        _ui.update { it.copy(threadMessages = shown, threadHasMore = shown.size < sorted.size) }
    }

    fun editDraftAddress(value: String) {
        _ui.update { it.copy(draftAddress = value) }
    }

    fun editDraftBody(value: String) {
        _ui.update { it.copy(draftBody = value) }
    }

    fun takeLink(compose: SmsCompose) {
        if (!compose.hasTarget) return
        val address = compose.address
        if (address.isNotBlank()) {
            val existing = _ui.value.conversations.firstOrNull { conversation ->
                PhoneNumbers.sameAddress(conversation.address, address)
            }
            if (existing != null && compose.body.isEmpty()) {
                openThread(existing)
                return
            }
        }
        openCompose(compose)
    }

    fun attach(uri: Uri) {
        viewModelScope.launch {
            val jpeg = withContext(Dispatchers.IO) { repository.prepareAttachment(uri) }
            if (jpeg == null) {
                _ui.update { it.copy(error = "COULD NOT READ IMAGE") }
            } else {
                _draftImage.value = jpeg
                _ui.update { it.copy(error = null) }
            }
        }
    }

    fun clearAttachment() {
        _draftImage.value = null
    }

    fun send() {
        val state = _ui.value
        val address = when (state.screen) {
            SmsScreen.Thread -> state.threadAddress
            else -> state.draftAddress
        }.trim()
        val body = state.draftBody.trimEnd()
        val image = _draftImage.value
        val fromCompose = state.screen == SmsScreen.Compose
        if (address.isEmpty() || (image == null && body.isBlank())) {
            _ui.update { it.copy(error = "Recipient and message are required") }
            return
        }
        if (image == null && !repository.hasSendPermission()) {
            _ui.update { it.copy(error = "SEND_SMS is not granted") }
            return
        }
        if (image != null && !repository.isDefaultSmsApp()) {
            _ui.update { it.copy(error = "SET DEFAULT SMS APP TO SEND MMS") }
            return
        }
        val item = stageOutgoing(
            threadId = if (state.screen == SmsScreen.Thread) state.threadId else 0L,
            address = address,
            body = body,
            image = image,
        )
        _draftImage.value = null
        threadLimit = ThreadWindow.PAGE
        val shown = OutgoingReconcile.threadSorted(all, pending, item.threadId, address)
        val window = ThreadWindow.slice(shown, threadLimit)
        _ui.update {
            it.copy(
                screen = SmsScreen.Thread,
                threadId = if (fromCompose) item.threadId else it.threadId,
                threadAddress = address,
                threadMessages = window,
                threadHasMore = window.size < shown.size,
                draftBody = "",
                draftBaselineBody = "",
                draftBaselineAddress = "",
                draftAddress = if (fromCompose) "" else it.draftAddress,
                error = null,
            )
        }
        viewModelScope.launch { dispatch(item) }
    }

    fun retry(message: SmsMessage) {
        if (message.type != TYPE_FAILED) return
        val local = pending.find { it.clientKey.isNotEmpty() && it.clientKey == message.clientKey }
        if (local != null) {
            pending = pending.map { if (it.clientKey == local.clientKey) it.copy(type = TYPE_OUTBOX) else it }
            republishThread()
            viewModelScope.launch { dispatch(local) }
            return
        }
        if (message.kind == MessageKind.MMS && message.id > 0L) {
            patchProvider(message.stableKey, TYPE_OUTBOX)
            viewModelScope.launch {
                val result = withContext(Dispatchers.IO) { repository.retryMms(message.id) }
                if (result.isFailure) {
                    patchProvider(message.stableKey, TYPE_FAILED)
                    _ui.update { it.copy(error = result.exceptionOrNull()?.message ?: "MMS SEND FAILED") }
                }
                refresh()
            }
            return
        }
        if (message.kind == MessageKind.SMS && message.body.isNotBlank()) {
            val item = stageOutgoing(message.threadId, message.address, message.body, image = null)
            republishThread()
            viewModelScope.launch { dispatch(item) }
        }
    }

    private fun stageOutgoing(threadId: Long, address: String, body: String, image: ByteArray?): PendingSend {
        val localId = nextLocalId--
        val clientKey = "p:$localId"
        val partId = if (image != null) {
            val id = nextLocalId--
            pendingImages[clientKey] = image
            id
        } else {
            0L
        }
        val item = PendingSend(
            localId = localId,
            clientKey = clientKey,
            threadId = threadId,
            address = address,
            body = body,
            date = System.currentTimeMillis(),
            kind = if (image != null) MessageKind.MMS else MessageKind.SMS,
            type = TYPE_OUTBOX,
            partId = partId,
            mime = if (image != null) "image/jpeg" else "",
        )
        pending = pending + item
        return item
    }

    private suspend fun dispatch(item: PendingSend) {
        val outcome = withContext(Dispatchers.IO) {
            if (item.kind == MessageKind.MMS) {
                val image = pendingImages[item.clientKey]
                if (image == null) {
                    Result.failure(IllegalStateException("MMS SEND FAILED"))
                } else {
                    repository.sendMms(item.address, item.body, image, item.date)
                }
            } else {
                repository.send(item.address, item.body, item.date)
            }
        }
        if (outcome.isFailure) {
            pending = pending.map { if (it.clientKey == item.clientKey) it.copy(type = TYPE_FAILED) else it }
            val fallback = if (item.kind == MessageKind.MMS) "MMS SEND FAILED" else "SEND FAILED"
            _ui.update { it.copy(error = outcome.exceptionOrNull()?.message ?: fallback) }
        }
        refresh()
        // SMS that the platform accepted but did not insert (not the default app) has no provider
        // row. Keep the optimistic bubble and move it to sent. A matched row was already dropped.
        if (outcome.isSuccess && item.kind == MessageKind.SMS && pending.any { it.clientKey == item.clientKey }) {
            pending = pending.map { if (it.clientKey == item.clientKey) it.copy(type = TYPE_SENT) else it }
            republishThread()
        }
    }

    private fun patchProvider(stableKey: String, type: Int) {
        all = all.map { if (it.stableKey == stableKey) it.copy(type = type) else it }
        republishThread()
    }

    fun openViewer(message: SmsMessage) {
        if (!message.hasImage()) return
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { repository.loadPart(message.partId) } ?: return@launch
            _viewer.value = Viewer(message.partId, message.mime.ifBlank { "image/jpeg" }, bytes)
        }
    }

    fun closeViewer() {
        _viewer.value = null
    }

    suspend fun partBytes(partId: Long): ByteArray? {
        if (partId < 0L) {
            val key = pending.firstOrNull { it.partId == partId }?.clientKey
            if (key != null) pendingImages[key]?.let { return it }
        }
        return withContext(Dispatchers.IO) { repository.loadPart(partId) }
    }

    fun save(partId: Long, mime: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { repository.savePart(partId, mime) }
            _ui.update { it.copy(menu = null, error = if (ok) null else "SAVE FAILED") }
        }
    }

    fun openConversationMenu(row: Conversation) {
        val state = _ui.value
        val flags = state.meta[row.threadId]
        _ui.update {
            it.copy(
                menu = SmsMenu.Conversation(
                    threadId = row.threadId,
                    label = Conversations.displayLabel(row.address, state.names),
                    pinned = flags?.pinned == true,
                    archived = flags?.archived == true,
                ),
            )
        }
    }

    fun openMessageMenu(message: SmsMessage) {
        _ui.update { it.copy(menu = SmsMenu.Message(message)) }
    }

    fun pin(threadId: Long, pinned: Boolean) {
        viewModelScope.launch {
            metaStore.setPinned(threadId, pinned)
            _ui.update { it.copy(menu = null) }
            refresh()
        }
    }

    fun archive(threadId: Long, archived: Boolean) {
        viewModelScope.launch {
            metaStore.setArchived(threadId, archived, System.currentTimeMillis())
            _ui.update { it.copy(menu = null) }
            refresh()
        }
    }

    fun askDeleteThread(threadId: Long, label: String) {
        _ui.update {
            it.copy(
                menu = SmsMenu.Confirm(
                    title = "DELETE THREAD?",
                    body = "Remove $label from this device. This cannot be undone.",
                    action = ConfirmAction.DeleteThread(threadId),
                ),
            )
        }
    }

    fun askDeleteMessage(message: SmsMessage) {
        _ui.update {
            it.copy(
                menu = SmsMenu.Confirm(
                    title = "DELETE MESSAGE?",
                    body = "Remove this message from the device. This cannot be undone.",
                    action = ConfirmAction.DeleteMessage(message),
                ),
            )
        }
    }

    fun confirmYes() {
        val action = (_ui.value.menu as? SmsMenu.Confirm)?.action ?: return
        _ui.update { it.copy(menu = null) }
        if (action is ConfirmAction.DeleteMessage && action.message.id < 0L) {
            val key = action.message.clientKey
            pending = pending.filterNot { it.clientKey == key }
            pendingImages.remove(key)
            aliases = aliases.filterValues { it != key }
            viewModelScope.launch {
                refresh()
                _ui.update { it.copy(error = null) }
            }
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                when (action) {
                    is ConfirmAction.DeleteThread -> {
                        val deleted = repository.deleteThread(action.threadId)
                        if (deleted) metaStore.remove(action.threadId)
                        deleted
                    }
                    is ConfirmAction.DeleteMessage -> repository.deleteMessage(action.message)
                }
            }
            refresh()
            _ui.update { state ->
                if (!ok) {
                    state.copy(error = "SET DEFAULT SMS APP TO DELETE")
                } else if (action is ConfirmAction.DeleteThread && state.threadId == action.threadId) {
                    state.copy(
                        screen = SmsScreen.Inbox,
                        threadId = 0L,
                        threadAddress = "",
                        threadMessages = emptyList(),
                        error = null,
                    )
                } else {
                    state.copy(error = null)
                }
            }
        }
    }

    fun dismissMenu() {
        _ui.update { it.copy(menu = null) }
    }

    fun dismissContacts() {
        viewModelScope.launch {
            metaStore.dismissContacts()
            _ui.update { it.copy(askContacts = false) }
        }
    }

    fun dismissError() {
        _ui.update { it.copy(error = null) }
    }

    fun showError(message: String) {
        _ui.update { it.copy(error = message) }
    }

    private fun applyTab(
        conversations: List<Conversation>,
        tab: InboxTab,
        meta: Map<Long, ConversationMeta>,
        query: String,
        names: Map<String, String>,
    ): List<Conversation> = Conversations.filter(InboxRules.filter(conversations, tab, meta), query, names)

    private data class Refresh(
        val messages: List<SmsMessage>,
        val readable: Boolean,
        val conversations: List<Conversation>,
        val meta: Map<Long, ConversationMeta>,
        val contactsDismissed: Boolean,
    )

    private data class ThreadSlice(
        val id: Long,
        val address: String,
        val messages: List<SmsMessage>,
        val hasMore: Boolean,
    )

    companion object {
        fun factory(
            repository: SmsRepository,
            meta: ConversationMetaStore,
            cache: ConversationCache? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = SmsViewModel(repository, meta, cache) as T
            }
    }
}
