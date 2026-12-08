@file:OptIn(ExperimentalAtomicApi::class)

package io.xbot.tdlib.client

import io.xbot.tdlib.TdLib
import io.xbot.tdlib.TdLibUnavailableException
import io.xbot.tdlib.api.AddLogMessage
import io.xbot.tdlib.api.AuthorizationStateClosed
import io.xbot.tdlib.api.Close
import io.xbot.tdlib.api.TdFunction
import io.xbot.tdlib.api.TdObject
import io.xbot.tdlib.api.Update
import io.xbot.tdlib.api.UpdateAuthorizationState
import io.xbot.tdlib.api.toTdJson
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndUpdate
import kotlin.concurrent.atomics.update
import kotlin.concurrent.atomics.updateAndFetch
import kotlin.time.Duration.Companion.seconds

internal typealias TdCallback = (Result<TdObject>) -> Unit

// td_receive serves every client of a TdLib and allows one caller: one loop per TdLib routes its events.
internal class TdReceiver private constructor(val tdLib: TdLib) {
    private val clients = AtomicReference(emptyMap<Int, AbstractTdClient>())
    private val callbacks = AtomicReference(emptyMap<Long, TdCallback>())
    private val nextExtra = AtomicLong(1)
    private val receiving = AtomicBoolean(false)

    fun register(client: AbstractTdClient) {
        clients.update { it + (client.id to client) }
        receive()
    }

    fun send(clientId: Int, function: TdFunction<*>, callback: TdCallback) {
        val extra = nextExtra.fetchAndAdd(1)
        callbacks.update { it + (extra to callback) }
        receive()
        try {
            tdLib.send(clientId, function.toTdJson().withExtra(extra))
        } catch (e: Throwable) {
            callbacks.update { it - extra }
            throw e
        }
    }

    fun close(clientId: Int) {
        val _ = runCatching { tdLib.send(clientId, Close.toTdJson()) }
    }

    private fun receive() {
        if (receiving.compareAndSet(expectedValue = false, newValue = true)) {
            scope.launchOnSingleThread("TdLib") { loop() }
        }
    }

    private suspend fun loop() {
        try {
            while (true) {
                val event = tdLib.receive(1.seconds) ?: continue
                val _ = runCatching { dispatch(TdEvent(event)) }
            }
        } catch (e: Throwable) {
            receiving.store(false)
            val cause = e as? TdLibUnavailableException ?: TdLibUnavailableException("TdLib.receive failed", e)
            callbacks.exchange(emptyMap()).values.forEach { val _ = runCatching { it(Result.failure(cause)) } }
            clients.exchange(emptyMap()).values.forEach {
                val _ = runCatching { it.receive(UpdateAuthorizationState(AuthorizationStateClosed), last = true) }
            }
        }
    }

    private suspend fun dispatch(event: TdEvent) {
        val decoded = runCatching { event.decode() }
        val update = decoded.getOrNull() as? Update
        val extra = event.extra ?: if (update == null) event.parsedExtra else null
        when {
            extra != null -> callbacks.fetchAndUpdate { it - extra }[extra]?.invoke(decoded)
            update != null -> deliver(update, event.clientId ?: event.parsedClientId ?: return)
            else -> decoded.exceptionOrNull()?.let { report(event, it) }
        }
    }

    private fun deliver(update: Update, clientId: Int) {
        val client = clients.load()[clientId] ?: return
        val last = update is UpdateAuthorizationState && update.authorizationState is AuthorizationStateClosed
        if (last) clients.update { it - clientId }
        client.receive(update, last)
    }

    // A td_api bug. Its message can quote the user's data, so only the type and the path are logged.
    private suspend fun report(event: TdEvent, cause: Throwable) {
        val path = PATH.find(cause.message.orEmpty())?.value?.let { " $it" }.orEmpty()
        val text = "tdlib-kmp can't decode ${event.type} (${cause::class.simpleName}$path). " +
            "This is a bug in tdlib-kmp, please report it at https://github.com/td-kmp/tdlib-kmp/issues"
        tdLib.execute(AddLogMessage(verbosityLevel = 1, text = text).toTdJson())
    }

    companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("TdReceiver"))
        private val receivers = AtomicReference(emptyMap<TdLib, TdReceiver>())

        fun of(tdLib: TdLib): TdReceiver =
            receivers.updateAndFetch { if (tdLib in it) it else it + (tdLib to TdReceiver(tdLib)) }.getValue(tdLib)
    }
}

private val PATH = Regex("""at path: \$\S*""")
