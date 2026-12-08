package io.xbot.tdlib.client

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext

@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
internal actual fun CoroutineScope.launchOnSingleThread(name: String, block: suspend CoroutineScope.() -> Unit) {
    val thread = newSingleThreadContext(name)
    launch(thread, block = block).invokeOnCompletion { thread.close() }
}
