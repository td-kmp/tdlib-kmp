package io.xbot.tdlib.client

import io.xbot.tdlib.api.AuthorizationStateClosed
import io.xbot.tdlib.api.GetOption
import io.xbot.tdlib.api.SetOption
import io.xbot.tdlib.api.UpdateOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TdClientScopeTest {
    @Test
    fun aClosedClientLetsItsScopeComplete() = fakeTdLibTest { tdLib ->
        coroutineScope {
            val client = TdClient.create(tdLib, this)
            launch {
                assertEquals("close", tdLib.sent.receive().type)
                tdLib.emitUpdate(client, CLOSED)
            }
            client.close()
        }
    }

    @Test
    fun cancellingItsScopeClosesTheInstance() = fakeTdLibTest(noAnswer) { tdLib ->
        val scope = CoroutineScope(Job())
        val client = TdClient.create(tdLib, scope)
        val pending = async { runCatching { client.send(GetOption(name = "version")) } }
        val request = tdLib.sent.receive()
        scope.cancel()
        assertEquals("close", tdLib.sent.receive().type)
        // What TDLib answers the requests of an instance it closes, and then its last event.
        tdLib.emit("""{"@type":"error","code":500,"message":"Request aborted","@extra":${request.extra},"@client_id":${client.id}}""")
        tdLib.emitUpdate(client, CLOSED)
        assertEquals(500, assertIs<TdException>(pending.await().exceptionOrNull()).code)
        client.authorizationState.first { it is AuthorizationStateClosed }
    }

    @Test
    fun itsScopeCompletesOnlyAfterTheClientsLastUpdate() = fakeTdLibTest { tdLib ->
        lateinit var client: TdClient
        coroutineScope {
            client = TdClient.create(tdLib, this)
            client.send(SetOption(name = "start"))
            tdLib.emitUpdate(client, CLOSED)
        }
        assertIs<AuthorizationStateClosed>(client.authorizationState.value)
    }

    @Test
    fun aClientWhoseScopeIsCancelledBeforeItsFirstRequestClosesToo() = fakeTdLibTest(noAnswer) { tdLib ->
        val scope = CoroutineScope(Job())
        val client = TdClient.create(tdLib, scope)
        scope.cancel()
        assertEquals("close", tdLib.sent.receive().type)
        tdLib.emitUpdate(client, CLOSED)
        client.authorizationState.first { it is AuthorizationStateClosed }
    }

    @Test
    fun aTestGivesItsBackgroundScope() = runTest {
        val tdLib = FakeTdLib()
        try {
            val client = TdClient.create(tdLib, backgroundScope)
            val option = async { client.updatesOf<UpdateOption>().first() }
            client.send(SetOption(name = "first"))
            tdLib.emitUpdate(client, option("x"))
            assertEquals("x", option.await().name)
        } finally {
            tdLib.stop()
        }
    }

    private companion object {
        const val CLOSED =
            """{"@type":"updateAuthorizationState","authorization_state":{"@type":"authorizationStateClosed"}}"""

        fun option(name: String) = """{"@type":"updateOption","name":"$name","value":{"@type":"optionValueEmpty"}}"""
    }
}
