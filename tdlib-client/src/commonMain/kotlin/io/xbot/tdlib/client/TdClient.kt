@file:OptIn(ExperimentalAtomicApi::class)

package io.xbot.tdlib.client

import io.xbot.tdlib.TdLib
import io.xbot.tdlib.api.AuthorizationState
import io.xbot.tdlib.api.Update
import io.xbot.tdlib.api.UpdateAuthorizationState
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.onSubscription
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * A [SuspendTdClient] whose updates are flows. The first collector of [updates] also gets the last updates before it,
 * up to 1000; [authorizationState] always holds the latest state.
 */
public class TdClient private constructor(tdLib: TdLib, job: CompletableJob) : SuspendTdClient(tdLib, job) {

    private val shared = MutableSharedFlow<Update>(extraBufferCapacity = Int.MAX_VALUE)
    private val kept = AtomicReference<Channel<Update>?>(Channel(KEPT_UPDATES, BufferOverflow.DROP_OLDEST))

    public val updates: SharedFlow<Update> = shared.onSubscription {
        kept.exchange(null)?.let {
            it.close()
            emitAll(it)
        }
    }

    public val authorizationState: StateFlow<AuthorizationState?>
        field = MutableStateFlow<AuthorizationState?>(null)

    override fun onUpdate(update: Update) {
        if (update is UpdateAuthorizationState) authorizationState.value = update.authorizationState
        if (kept.load()?.trySend(update)?.isSuccess != true) shared.tryEmit(update)
    }

    public companion object {
        /** A new instance of [tdLib]: [io.xbot.tdlib.NativeTdLib], or a [io.xbot.tdlib.WorkerTdLib] on the web. */
        public fun create(tdLib: TdLib, scope: CoroutineScope = TdReceiver.scope): TdClient =
            TdClient(tdLib, Job(scope.coroutineContext[Job]))
    }
}

public inline fun <reified T : Update> TdClient.updatesOf(): Flow<T> = updates.filterIsInstance<T>()

internal const val KEPT_UPDATES = 1000
