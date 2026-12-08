package io.xbot.tdlib.client

import io.xbot.tdlib.TdLib
import io.xbot.tdlib.api.AuthorizationStateClosed
import io.xbot.tdlib.api.GetOption
import io.xbot.tdlib.api.Ok
import io.xbot.tdlib.api.OptionValueString
import io.xbot.tdlib.api.SetOption
import io.xbot.tdlib.api.Update
import io.xbot.tdlib.api.UpdateOption
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TdReceiverTest {
    @Test
    fun concurrentRequestsGetTheirOwnAnswers() = fakeTdLibTest(
        answer = { request, clientId ->
            """{"@type":"optionValueString","value":"${request.name}","@extra":${request.extra},"@client_id":$clientId}"""
        },
    ) { tdLib ->
        val client = TdClient.create(tdLib)
        val names = List(REQUESTS) { "option$it" }
        val answers = names.map { async { client.send(GetOption(name = it)) } }.awaitAll()
        assertEquals(names, answers.map { (it as OptionValueString).value })
    }

    @Test
    fun anAnswerLaidOutAnotherWayIsRouted() = fakeTdLibTest(
        answer = { request, clientId ->
            """{ "@extra": ${request.extra}, "@client_id": $clientId, "@type": "ok" }"""
        },
    ) { tdLib ->
        val client = TdClient.create(tdLib)
        assertEquals(Ok, client.send(SetOption(name = "name")))
    }

    @Test
    fun anAnswerThatCannotBeDecodedFailsOnlyItsRequest() = fakeTdLibTest(
        answer = { request, clientId ->
            val type = if (request.name == "unknown") "noSuchType" else "ok"
            """{"@type":"$type","@extra":${request.extra},"@client_id":$clientId}"""
        },
    ) { tdLib ->
        val client = TdClient.create(tdLib)
        assertFailsWith<SerializationException> { client.send(SetOption(name = "unknown")) }
        assertEquals(Ok, client.send(SetOption(name = "name")))
    }

    @Test
    fun aRequestToAClosedClientGetsItsAnswer() = fakeTdLibTest(
        // What TDLib answers a closed client with.
        answer = { request, clientId ->
            """{"@type":"error","code":500,"message":"Request aborted","@extra":${request.extra},"@client_id":$clientId}"""
        },
    ) { tdLib ->
        val client = TdClient.create(tdLib)
        tdLib.emitUpdate(client, CLOSED)
        client.authorizationState.first { it is AuthorizationStateClosed }
        assertEquals(500, assertFailsWith<TdException> { client.send(GetOption(name = "version")) }.code)
    }

    @Test
    fun unconfinedCodeAppliesUpdatesAndAnswersInTdLibsOrder() = fakeTdLibTest(noAnswer) { tdLib ->
        val client = TdClient.create(tdLib)
        val applied = Channel<String>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Unconfined) {
            client.updatesOf<UpdateOption>().collect { applied.trySend(it.name) }
        }
        launch(Dispatchers.Unconfined) {
            applied.trySend((client.send(GetOption(name = "version")) as OptionValueString).value)
        }
        val request = tdLib.sent.receive()
        tdLib.emitUpdate(client, option("before"))
        tdLib.emit("""{"@type":"optionValueString","value":"answer","@extra":${request.extra},"@client_id":${client.id}}""")
        tdLib.emitUpdate(client, option("after"))
        assertEquals(listOf("before", "answer", "after"), List(3) { applied.receive() })
        collector.cancel()
    }

    @Test
    fun anAbstractClientGetsUpdatesAndAnswersOnTheLoopInTdLibsOrder() = fakeTdLibTest(noAnswer) { tdLib ->
        val client = RecordingClient(tdLib, Job())
        client.request()
        val request = tdLib.sent.receive()
        tdLib.emitUpdate(client, option("before"))
        tdLib.emit("""{"@type":"optionValueString","value":"answer","@extra":${request.extra},"@client_id":${client.id}}""")
        tdLib.emitUpdate(client, option("after"))
        assertEquals(listOf("before", "answer", "after"), List(3) { client.events.receive() })
    }

    @Test
    fun anUpdateThatCannotBeDecodedIsLoggedWithoutItsContent() = fakeTdLibTest { tdLib ->
        val client = TdClient.create(tdLib)
        tdLib.emitUpdate(client, """{"@type":"updateOption","name":"SECRET","value":{"@type":"noSuchValue"}}""")
        val log = tdLib.executed.receive()
        val text = log.getValue("text").jsonPrimitive.content
        assertEquals("addLogMessage", log.getValue("@type").jsonPrimitive.content)
        assertTrue("updateOption" in text && "at path: $" in text && "github.com/td-kmp/tdlib-kmp/issues" in text, text)
        assertFalse("SECRET" in text, text)
    }

    private companion object {
        const val REQUESTS = 200
        const val CLOSED =
            """{"@type":"updateAuthorizationState","authorization_state":{"@type":"authorizationStateClosed"}}"""

        fun option(name: String) = """{"@type":"updateOption","name":"$name","value":{"@type":"optionValueEmpty"}}"""
    }
}

private class RecordingClient(tdLib: TdLib, job: CompletableJob) : AbstractTdClient(tdLib, job) {
    val events = Channel<String>(Channel.UNLIMITED)

    fun request() = send(GetOption(name = "version")) { events.trySend((it.getOrThrow() as OptionValueString).value) }

    override fun onUpdate(update: Update) {
        if (update is UpdateOption) events.trySend(update.name)
    }
}
