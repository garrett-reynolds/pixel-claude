package com.reynolds.pixelclaude.watch

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import com.reynolds.pixelclaude.chat.ChatLogic
import com.reynolds.pixelclaude.chat.Clock
import com.reynolds.pixelclaude.hermes.HermesConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Owns the Chat logic for the whole process, so the Chat and its in-flight stream outlive any
 * one MainActivity (swipe-to-dismiss finishes it) and the tile can continue an open Chat.
 */
class PixelClaudeApplication : Application() {
    /** Lives as long as the process; never cancelled. */
    private val chatScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val chat: ChatLogic by lazy {
        ChatLogic(
            claude = HermesConnection(
                baseUrl = BuildConfig.HERMES_BASE_URL,
                apiKey = BuildConfig.HERMES_API_KEY,
                hasNetwork = {
                    val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                    manager.activeNetwork != null
                },
            ),
            // Counts time asleep too, and never jumps when the wall clock is changed.
            clock = Clock { SystemClock.elapsedRealtime() },
            scope = chatScope,
        )
    }
}
