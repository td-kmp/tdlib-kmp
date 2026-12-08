# Client

`TdClient` is one TDLib instance. Create it from a `TdLib`: `NativeTdLib` on every target except the web, [`WorkerTdLib`](web.md) there.

```kotlin
val client = TdClient.create(NativeTdLib)
```

`create` returns at once, so a DI container can make the client. The client lives in the scope you give it, as a coroutine launched there would: cancelling the scope closes the instance, and the scope completes only once it is closed. By default it lives in the library's own scope. A test gives `runTest`'s `backgroundScope`.

```kotlin
val client = TdClient.create(NativeTdLib, applicationScope)
```

## Signing in

Get an `apiId` and an `apiHash` at [my.telegram.org](https://my.telegram.org). TDLib says what it needs next through `authorizationState`:

```kotlin
suspend fun signIn(client: TdClient, databaseDirectory: String, ask: suspend (String) -> String) {
    client.send(GetOption(name = "version")) // any request starts TDLib
    client.authorizationState.filterNotNull().first { state ->
        when (state) {
            is AuthorizationStateWaitTdlibParameters -> client.send(
                SetTdlibParameters(
                    databaseDirectory = databaseDirectory,
                    apiId = API_ID,
                    apiHash = API_HASH,
                    systemLanguageCode = "en",
                    deviceModel = "Desktop",
                    applicationVersion = "1.0",
                ),
            )
            is AuthorizationStateWaitPhoneNumber ->
                client.send(SetAuthenticationPhoneNumber(phoneNumber = ask("Phone number")))
            is AuthorizationStateWaitCode ->
                client.send(CheckAuthenticationCode(code = ask("Code")))
            is AuthorizationStateWaitPassword ->
                client.send(CheckAuthenticationPassword(password = ask("Password")))
            else -> Unit
        }
        state is AuthorizationStateReady
    }
}
```

`databaseDirectory` is a writable directory, one per client: under `context.filesDir` on Android, under the worker's storage on the web.

## Requests

`send` suspends until TDLib answers and returns the result. An error from TDLib is thrown as `TdException`.

```kotlin
val chat: Chat = client.send(GetChat(chatId = 42))

try {
    client.send(GetChat(chatId = 42))
} catch (e: TdException) {
    println("${e.code}: ${e.error.message}")
}
```

A request reaches TDLib before `send` suspends, so requests made one after another reach it in that order.

The functions TDLib documents as "Can be called synchronously" also work through `execute`:

```kotlin
val entities: TextEntities = client.execute(GetTextEntities(text = "@telegram"))
```

What td_api.tl documents as for bots only, functions, objects and fields, carries `@TdBotsOnly`, and what is for testing TDLib carries `@TdTestOnly`. Using either warns until you opt in: `@OptIn(TdBotsOnly::class)`, or `optIn.add("io.xbot.tdlib.api.TdBotsOnly")` in the compiler options of a bot.

## Updates

```kotlin
scope.launch { client.updates.collect { update -> println(update) } }

scope.launch { client.updatesOf<UpdateNewMessage>().collect { println(it.message) } }
```

TDLib starts sending updates with the first request. The first collector, of `updates` or of `updatesOf`, also gets the last updates before it, up to 1000; later collectors get only those after they subscribe, so collect everything in one place first. `updatesOf<T>()` is `updates.filterIsInstance<T>()`. `authorizationState` always holds the latest state.

### Order

TDLib requires applying updates and answers in the order they arrive. `TdClient` doesn't keep that order: its collectors and the callers of `send` resume on their own dispatchers. A client that keeps a cache built from updates extends `SuspendTdClient` or `AbstractTdClient` instead. Its `onUpdate`, and the callback of the protected `send`, run on the TdLib's thread, one at a time in TDLib's order:

```kotlin
class CachingClient(tdLib: TdLib, job: CompletableJob) : SuspendTdClient(tdLib, job) {
    val cache = ChatCache()

    override fun onUpdate(update: Update) = cache.apply(update)

    fun loadHistory(chatId: Long) = send(GetChatHistory(chatId = chatId, limit = 50)) { result ->
        result.onSuccess(cache::apply)
    }
}

val client = CachingClient(NativeTdLib, Job(scope.coroutineContext[Job]))
```

That thread serves every client of the `TdLib`, so keep both short: the next event waits for them. Code in `Dispatchers.Unconfined` that collects the updates of a `TdClient` or calls its `send` runs there too, and sees the same order as long as it doesn't suspend.

## Closing

```kotlin
client.close()
```

Close every client before the process exits, or data can be lost. Cancelling the client's scope closes it too, without waiting for TDLib.

## Logging

TDLib writes its log to stderr and is verbose by default. Lower the level, or receive the messages yourself:

```kotlin
client.execute(SetLogVerbosityLevel(newVerbosityLevel = 1)) // errors only

NativeTdLib.setLogMessageHandler(maxVerbosityLevel = 2) { level, message -> println("[$level] $message") }
```

## JSON interface

Without the client, `tdlib-kmp` is TDLib's JSON interface, the same on every target:

```kotlin
val tdLib: TdLib = NativeTdLib
val clientId = tdLib.createClientId()
tdLib.send(clientId, """{"@type":"getOption","name":"version","@extra":"1"}""")
val event: String? = tdLib.receive(timeout = 10.seconds) // an update or an answer; null after the timeout
```

Only one coroutine may wait in `receive` at a time.
