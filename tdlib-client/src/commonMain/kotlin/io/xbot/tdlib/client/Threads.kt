package io.xbot.tdlib.client

import kotlinx.coroutines.CoroutineScope

internal expect fun CoroutineScope.launchOnSingleThread(name: String, block: suspend CoroutineScope.() -> Unit)
