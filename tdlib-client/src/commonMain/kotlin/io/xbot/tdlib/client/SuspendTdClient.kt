package io.xbot.tdlib.client

import io.xbot.tdlib.TdLib
import io.xbot.tdlib.api.TdFunction
import io.xbot.tdlib.api.TdObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.completeWith

/** An [AbstractTdClient] whose requests suspend until TDLib answers them. */
public abstract class SuspendTdClient(tdLib: TdLib, job: CompletableJob) : AbstractTdClient(tdLib, job) {
    /** @throws TdException when TDLib answers with an error. */
    public suspend fun <R : TdObject> send(function: TdFunction<R>): R =
        CompletableDeferred<R>().also { send(function, it::completeWith) }.await()
}
