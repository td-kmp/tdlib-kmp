package io.xbot.tdlib.api

import io.xbot.tdlib.client.testTdLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class TdApiTest {
    private val tdLib = testTdLib()

    private fun test(body: suspend () -> Unit) = runTest {
        withContext(Dispatchers.Default) {
            withTimeout(60.seconds) {
                tdLib.execute(SetLogVerbosityLevel(newVerbosityLevel = 1).toTdJson())
                body()
            }
        }
    }

    private suspend fun <R : TdObject> execute(function: TdFunction<R>): TdObject =
        parseTdObject(checkNotNull(tdLib.execute(function.toTdJson())))

    @Test
    fun functionsEncodeWithTypeDiscriminator() {
        val json = GetChatHistory(chatId = 42, fromMessageId = 1L shl 40, limit = 10).toTdJson()
        assertTrue("\"@type\":\"getChatHistory\"" in json, json)
        assertTrue("\"chat_id\":42" in json, json)
    }

    @Test
    fun polymorphicResultsDecode() = test {
        val version = execute(GetOption(name = "version"))
        assertIs<OptionValueString>(version)
        assertTrue(version.value.isNotEmpty())
    }

    @Test
    fun nestedObjectsDecode() = test {
        val entities = execute(GetTextEntities(text = "@telegram /test https://telegram.org"))
        assertIs<TextEntities>(entities)
        assertEquals(
            listOf(TextEntityTypeMention, TextEntityTypeBotCommand, TextEntityTypeUrl),
            entities.entities.map { it.type },
        )
    }

    @Test
    fun errorsDecode() = test {
        val error = execute(GetOption(name = ""))
        assertIs<Error>(error)
    }

    @Test
    fun int64RoundTripsThroughTdlib() = test {
        // getPushReceiverId returns the first 8 bytes of "p": here Long.MAX_VALUE, beyond a double's precision.
        val id = execute(GetPushReceiverId(payload = """{"p":"_________38AAAAAAAAAAA=="}"""))
        assertEquals(PushReceiverId(id = Long.MAX_VALUE), id)

        val ids = TdJson.decodeFromString(EmojiStatusCustomEmojis.serializer(), """{"custom_emoji_ids":["1","-2"]}""")
        assertEquals(listOf(1L, -2L), ids.customEmojiIds)
    }

    @Test
    fun bytesAsBase64() {
        val json = SetTdlibParameters(databaseEncryptionKey = byteArrayOf(1, 2, 3)).toTdJson()
        assertTrue("\"database_encryption_key\":\"AQID\"" in json, json)
    }

    @Test
    @OptIn(TdBotsOnly::class)
    fun objectsWithBytesAreEqualByContent() {
        val json = """{"@type":"minithumbnail","width":1,"height":1,"data":"AQID"}"""
        assertEquals(parseTdObject(json), parseTdObject(json))
        assertEquals(parseTdObject(json).hashCode(), parseTdObject(json).hashCode())
        val files = { InputPassportElementErrorSourceFiles(fileHashes = listOf(byteArrayOf(1), byteArrayOf(2, 3))) }
        assertEquals(files(), files())
        assertEquals(files().hashCode(), files().hashCode())
    }

    @Test
    fun aDraftReplyWithoutAQuoteDecodes() {
        // TDLib leaves out an object field that is null.
        val update = parseTdObject(
            """{"@type":"updateChatDraftMessage","chat_id":1,"draft_message":{"@type":"draftMessage",""" +
                """"reply_to":{"@type":"inputMessageReplyToMessage","message_id":2},"date":3,""" +
                """"content":{"@type":"draftMessageContentText","text":{"@type":"formattedText","text":"hi"}},""" +
                """"suggested_post_info":{"@type":"inputSuggestedPostInfo"}},"positions":[]}""",
        )
        val draft = assertNotNull(assertIs<UpdateChatDraftMessage>(update).draftMessage)
        assertEquals(null, assertIs<InputMessageReplyToMessage>(draft.replyTo).quote)
        assertEquals(null, assertNotNull(draft.suggestedPostInfo).price)
    }

    @Test
    fun messagesThatWereNotFoundAreNull() {
        val messages = parseTdObject("""{"@type":"messages","total_count":2,"messages":[null,null]}""")
        assertEquals(Messages(totalCount = 2, messages = listOf(null, null)), messages)
    }

    @Test
    fun objectsThatMayBePassedAsNullCanBeLeftOut() {
        val photo = SendMessage(
            chatId = 1,
            replyTo = InputMessageReplyToMessage(messageId = 2),
            inputMessageContent = InputMessagePhoto(photo = InputPhoto(photo = InputFileLocal(path = "/a.jpg"))),
        )
        assertEquals(
            """{"@type":"sendMessage","chat_id":1,"reply_to":{"@type":"inputMessageReplyToMessage","message_id":2},""" +
                """"input_message_content":{"@type":"inputMessagePhoto","photo":{"photo":{"@type":"inputFileLocal","path":"/a.jpg"}}}}""",
            photo.toTdJson(),
        )
        val settings = SetAuthenticationPhoneNumber(
            phoneNumber = "+15550100",
            settings = PhoneNumberAuthenticationSettings(allowMissedCall = true),
        )
        assertTrue("\"settings\":{\"allow_missed_call\":true}" in settings.toTdJson(), settings.toTdJson())
        val poll = SendMessage(chatId = 1, inputMessageContent = InputMessagePoll(question = FormattedText(text = "?"), type = InputPollTypeRegular()))
        assertTrue("description" !in poll.toTdJson(), poll.toTdJson())
    }
}
