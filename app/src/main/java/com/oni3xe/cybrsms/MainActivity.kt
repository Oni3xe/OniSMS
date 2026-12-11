package com.oni3xe.cybrsms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.oni3xe.chromekit.theme.ChromekitThemeState
import com.oni3xe.cybrsms.data.ConversationCache
import com.oni3xe.cybrsms.data.ConversationMetas
import com.oni3xe.cybrsms.data.SmsRepository
import com.oni3xe.cybrsms.data.SmsUri
import com.oni3xe.cybrsms.ui.SmsRoot
import com.oni3xe.cybrsms.ui.SmsViewModel
import java.io.File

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
        takeLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeLink(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.reloadOnResume()
    }

    private fun takeLink(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SENDTO && action != Intent.ACTION_VIEW) return
        val compose = SmsUri.parse(
            uri = intent.dataString,
            smsBody = intent.getStringExtra("sms_body"),
            text = intent.getStringExtra(Intent.EXTRA_TEXT),
        )
        if (compose.hasTarget) vm.takeLink(compose)
    }
}
