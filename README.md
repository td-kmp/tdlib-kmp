# tdlib-kmp

[![Maven Central](https://img.shields.io/maven-central/v/io.github.xephosbot/tdlib-kmp?label=Maven%20Central)](https://central.sonatype.com/artifact/io.github.xephosbot/tdlib-kmp)

[TDLib](https://github.com/tdlib/td), the Telegram client library, for Kotlin Multiplatform: a coroutine client with a typed API.

## Platforms

| Platform | Targets |
|---|---|
| Android | `android` |
| JVM | `jvm` on macOS, Linux and Windows |
| iOS | `iosArm64`, `iosSimulatorArm64`, `iosX64` |
| macOS | `macosArm64` |
| tvOS | `tvosArm64`, `tvosSimulatorArm64` |
| watchOS | `watchosArm64`, `watchosDeviceArm64`, `watchosSimulatorArm64` |
| Linux | `linuxX64`, `linuxArm64` |
| Windows | `mingwX64` |
| Web | `js`, `wasmJs` |

TDLib itself is included for every target. On the web it runs in a [Web Worker](docs/web.md) that your application adds.

Requires Kotlin 2.5, Java 21 on the JVM, and API level 24 with [`jvmTarget` 21](docs/platforms.md#android) on Android.

## Setup

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.xephosbot:tdlib-kmp-client:1.8.71-1.0.0-alpha04")
        }
    }
}
```

The version is `<TDLib version>-<library version>`.

| Artifact | Contains |
|---|---|
| `tdlib-kmp-client` | `TdClient` and the typed API |
| `tdlib-kmp` | TDLib's JSON interface only |

The typed API is large. If the build runs out of memory, raise the heap in `gradle.properties`:

```properties
org.gradle.jvmargs=-Xmx3g
kotlin.daemon.jvmargs=-Xmx3g
```

## Usage

```kotlin
val client = TdClient.create(NativeTdLib)

val me: User = client.send(GetMe)

scope.launch {
    client.updatesOf<UpdateNewMessage>().collect { println(it.message) }
}

client.close()
```

Functions and types are generated from TDLib's [`td_api.tl`](https://github.com/tdlib/td/blob/master/td/generate/scheme/td_api.tl) and keep its names, so the [TDLib documentation](https://core.telegram.org/tdlib/getting-started) applies.

## Documentation

- [Client](docs/client.md): signing in, requests, updates, errors, logging
- [Platforms](docs/platforms.md): Android, JVM, Kotlin/Native
- [Web](docs/web.md): TDLib in a Web Worker

## License

[Boost Software License 1.0](LICENSE)
