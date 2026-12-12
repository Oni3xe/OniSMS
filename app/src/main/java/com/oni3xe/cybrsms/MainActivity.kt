package com.oni3xe.cybrsms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.oni3xe.chromekit.theme.ChromekitThemeState
import com.oni3xe.cybrsms.data.ConversationCache
import com.oni3xe.cybrsms.data.ConversationMetas
import com.oni3xe.cybrsms.data.SmsRepository
import com.oni3xe.cybrsms.data.SmsUri
import com.oni3xe.cybrsms.notify.ActiveConversation
import com.oni3xe.cybrsms.notify.ActiveView
import com.oni3xe.cybrsms.notify.IncomingNotifier
import com.oni3xe.cybrsms.ui.SmsRoot
import com.oni3xe.cybrsms.ui.SmsScreen
import com.oni3xe.cybrsms.ui.SmsViewModel
import java.io.File
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: SmsViewModel by viewModels {
        SmsViewModel.factory(
            SmsRepository(applicationContext),
            ConversationMetas.get(applicationContext),
            ConversationCache(File(applicationContext.noBackupFilesDir, "inbox-cache-v1.txt")),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Before any Compose read. Debug builds may trust the box debug launcher cert; release stays fail-closed.
        ChromekitThemeState.get(applicationContext, allowDebug = BuildConfig.DEBUG || BuildConfig.TRUST_BOX_SIGNED_LAUNCHER)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { SmsRoot(vm, onResumeRole = vm::reload) }
        // Tell the notifier which conversation is on screen, and clear its alert once it is.
        lifecycleScope.launch {
            vm.ui.map { Triple(it.screen == SmsScreen.Thread, it.threadId, it.threadAddress) }
                .distinctUntilChanged()
                .collect { syncActive() }
        }
        takeLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeLink(intent)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        syncActive()
        vm.reloadOnResume()
    }

    override fun onPause() {
        visible = false
        syncActive()
        super.onPause()
    }

    private var visible = false

    private fun syncActive() {
        val state = vm.ui.value
        val inThread = state.screen == SmsScreen.Thread
        ActiveConversation.set(
            ActiveView(
                appVisible = visible,
                threadId = if (inThread) state.threadId else 0L,
                address = if (inThread) state.threadAddress else "",
            ),
        )
        if (visible && inThread) IncomingNotifier.cancel(applicationContext, state.threadId, state.threadAddress)
    }

    private fun takeLink(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == IncomingNotifier.ACTION_OPEN_THREAD) {
            val address = intent.getStringExtra(IncomingNotifier.EXTRA_ADDRESS).orEmpty()
            val threadId = intent.getLongExtra(IncomingNotifier.EXTRA_THREAD_ID, 0L)
            // Handled once: a recreate must not reopen the thread the user has since left.
            intent.action = Intent.ACTION_MAIN
            if (threadId > 0L || address.isNotBlank()) vm.openFromNotification(threadId, address)
            return
        }
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SENDTO && action != Intent.ACTION_VIEW) return
        val compose = SmsUri.parse(
            uri = intent.dataString,
            smsBody = intent.getStringExtra("sms_body"),
            text = intent.getStringExtra(Intent.EXTRA_TEXT),
        )
        if (compose.hasTarget) vm.takeLink(compose)
    }
}
