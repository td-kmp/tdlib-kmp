# Web

On `js` and `wasmJs`, TDLib runs in a [Web Worker](https://developer.mozilla.org/en-US/docs/Web/API/Web_Workers_API), off the main thread. The library talks to the worker through `WorkerTdLib`; your application provides the worker.

## 1. Add the worker

Copy [`worker.js`](../tdlib-web-worker-test/web-worker/worker.js) from this repository into your module, next to a `package.json`:

```
worker/
├── package.json
└── worker.js
```

```json
{
  "name": "tdlib-worker",
  "version": "0.0.0",
  "peerDependencies": {
    "@td-kmp/tdlib-wasm": "*"
  }
}
```

## 2. Declare the npm packages

```kotlin
kotlin {
    js { browser(); useEsModules(); binaries.executable() }
    wasmJs { browser(); binaries.executable() }

    sourceSets {
        webMain.dependencies {
            npm("tdlib-worker", layout.projectDirectory.dir("worker").asFile)
            npm("@td-kmp/tdlib-wasm", "https://github.com/td-kmp/td-pack/releases/download/v1.8.69/tdlib-web.tgz")
        }
    }
}
```

`@td-kmp/tdlib-wasm` is TDLib built for the web by [td-pack](https://github.com/td-kmp/td-pack). The version in its URL must be the `<TDLib version>` part of this library's version: the typed API is generated for one TDLib version.

## 3. Create the client

```kotlin
suspend fun createClient(): TdClient = TdClient.create(WorkerTdLib(createWorker()))

@OptIn(ExperimentalWasmJsInterop::class)
fun createWorker(): Worker =
    js("""new Worker(new URL("tdlib-worker/worker.js", import.meta.url), { type: "module" })""")
```

From here the client works as on [every other platform](client.md).

## Storage

The worker owns the files. This one keeps `/tdlib` in IndexedDB and writes it every 5 seconds and when a client closes, so put `databaseDirectory` under it, for example `/tdlib/db`. Everything outside `/tdlib` is in memory and is gone with the worker.

Run one worker per storage at a time: two would overwrite each other's files.

## Limitations

- TDLib connects to Telegram over WebSockets only and cannot use a proxy.
- `SharedArrayBuffer` is not used, so the page needs no COOP or COEP headers.

## Your own worker

`worker.js` is one implementation of a small message protocol, described in the [`WorkerTdLib` KDoc](../tdlib/src/webMain/kotlin/io/xbot/tdlib/WorkerTdLib.kt). Write your own to store files differently.
