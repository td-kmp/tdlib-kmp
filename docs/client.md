# Client

`TdClient` is one TDLib instance. Create it from a `TdLib`: `NativeTdLib` on every target except the web, [`WorkerTdLib`](web.md) there.

```kotlin
val client = TdClient.create(NativeTdLib)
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

Requests reach TDLib in the order `send` was called.

The functions TDLib documents as "Can be called synchronously" also work through `execute`:

```kotlin
val entities: TextEntities = client.execute(GetTextEntities(text = "@telegram"))
```

## Updates

```kotlin
scope.launch { client.updates.collect { update -> println(update) } }

scope.launch { client.updatesOf<UpdateNewMessage>().collect { println(it.message) } }
```

Updates are not replayed, and TDLib starts sending them with the first request, so start collecting before it. `authorizationState` always holds the latest state.

## Closing

```kotlin
client.close()
```

Close every client before the process exits, or data can be lost.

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
