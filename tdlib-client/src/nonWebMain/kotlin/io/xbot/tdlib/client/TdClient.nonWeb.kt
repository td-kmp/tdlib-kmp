package io.xbot.tdlib.client

import io.xbot.tdlib.NativeTdLib
import kotlinx.coroutines.CoroutineScope

/** A new instance of the process's TDLib, [NativeTdLib]: see [TdClient.Companion.create]. */
public fun TdClient.Companion.create(scope: CoroutineScope = TdReceiver.scope): TdClient = create(NativeTdLib, scope)
