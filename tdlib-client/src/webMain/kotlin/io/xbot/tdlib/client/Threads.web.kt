package io.xbot.tdlib.client

import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// The web has one thread.
internal actual fun CoroutineScope.launchOnSingleThread(name: String, block: suspend CoroutineScope.() -> Unit) {
    val _ = launch(CoroutineName(name), block = block)
}
