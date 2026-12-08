package io.xbot.tdlib.client

import io.xbot.tdlib.TdLib
import io.xbot.tdlib.api.Close
import io.xbot.tdlib.api.Error
import io.xbot.tdlib.api.TdFunction
import io.xbot.tdlib.api.TdObject
import io.xbot.tdlib.api.Update
import io.xbot.tdlib.api.parseTdObject
import io.xbot.tdlib.api.toTdJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CompletableJob

/**
 * A TDLib instance as TDLib's own clients see it: [onUpdate] and the callbacks of [send] run on the TdLib's thread,
 * one at a time in TDLib's order. It lives in [job]: cancelling it closes the instance, and it completes once TDLib
 * has released the instance.
 */
public abstract class AbstractTdClient(tdLib: TdLib, private val job: CompletableJob) {

    public val id: Int = tdLib.createClientId()
    private val receiver = TdReceiver.of(tdLib)
    private val released = CompletableDeferred<Unit>()

    init {
        receiver.register(this)
        job.invokeOnCompletion { if (it != null) receiver.close(id) }
    }

    protected abstract fun onUpdate(update: Update)

    /** [onResult] runs on the TdLib's thread; an error from TDLib comes as a [TdException]. */
    protected fun <R : TdObject> send(function: TdFunction<R>, onResult: (Result<R>) -> Unit) {
        receiver.send(id, function) { onResult(it.mapCatching(::result)) }
    }

    /** Runs one of the functions TDLib can execute synchronously (getTextEntities, getOption, ...). */
    public suspend fun <R : TdObject> execute(function: TdFunction<R>): R =
        result(parseTdObject(checkNotNull(receiver.tdLib.execute(function.toTdJson())) { "TDLib returned no result" }))

    /** Closes the instance and waits until TDLib has released it. */
    public suspend fun close() {
        if (!released.isCompleted) {
            val _ = runCatching { send(Close) {} }
        }
        released.await()
    }

    internal fun receive(update: Update, last: Boolean) {
        try {
            onUpdate(update)
        } finally {
            if (last) {
                released.complete(Unit)
                job.complete()
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun <R : TdObject> result(value: TdObject): R = if (value is Error) {
    throw TdException(value)
} else {
    value as R
}