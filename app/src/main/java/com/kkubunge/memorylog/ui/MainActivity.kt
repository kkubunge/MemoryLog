package com.kkubunge.memorylog.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.kkubunge.memorylog.App
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IncomingSharePayload(
    val requestId: Long,
    val text: String = "",
    val imageUris: List<Uri> = emptyList(),
)

data class IncomingSetupLink(
    val requestId: Long,
    val rawUri: String,
)

class MainActivity : ComponentActivity() {

    private val app: App
        get() = application as App

    private val _incomingShare = MutableStateFlow<IncomingSharePayload?>(null)
    private val _incomingSetup = MutableStateFlow<IncomingSetupLink?>(null)
    private val _resumeTick = MutableStateFlow(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        setContent {
            MemoryLogApp(
                repository = app.repository,
                updater = app.updater,
                incomingShareFlow = _incomingShare.asStateFlow(),
                onConsumeShare = { _incomingShare.value = null },
                incomingSetupFlow = _incomingSetup.asStateFlow(),
                onConsumeSetup = { _incomingSetup.value = null },
                resumeTickFlow = _resumeTick.asStateFlow(),
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        app.updater.resumePendingInstallIfPermitted()
        _resumeTick.value = System.currentTimeMillis()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        // 1. memorylog://setup?data=... 딥링크 처리
        if (intent.action == Intent.ACTION_VIEW) {
            val dataUri = intent.data?.toString().orEmpty()
            if (dataUri.startsWith("memorylog://setup", ignoreCase = true)) {
                _incomingSetup.value = IncomingSetupLink(
                    requestId = System.currentTimeMillis(),
                    rawUri = dataUri,
                )
            }
            return
        }

        // 2. 외부 앱에서 텍스트/이미지 공유 처리
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val singleUri = getParcelableExtraCompat<Uri>(intent, Intent.EXTRA_STREAM)
            val uris = if (singleUri != null) listOf(singleUri) else emptyList()
            if (text.isNotEmpty() || uris.isNotEmpty()) {
                _incomingShare.value = IncomingSharePayload(
                    requestId = System.currentTimeMillis(),
                    text = text,
                    imageUris = uris,
                )
            }
        } else if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val uris = getParcelableArrayListExtraCompat<Uri>(intent, Intent.EXTRA_STREAM).orEmpty()
            if (text.isNotEmpty() || uris.isNotEmpty()) {
                _incomingShare.value = IncomingSharePayload(
                    requestId = System.currentTimeMillis(),
                    text = text,
                    imageUris = uris,
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private inline fun <reified T : android.os.Parcelable> getParcelableExtraCompat(intent: Intent, key: String): T? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, T::class.java)
        } else {
            intent.getParcelableExtra(key) as? T
        }
    }

    @Suppress("DEPRECATION")
    private inline fun <reified T : android.os.Parcelable> getParcelableArrayListExtraCompat(
        intent: Intent,
        key: String,
    ): ArrayList<T>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, T::class.java)
        } else {
            intent.getParcelableArrayListExtra(key)
        }
    }
}
