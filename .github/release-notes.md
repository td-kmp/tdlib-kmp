TDLib **@TDLIB@** for Kotlin Multiplatform: Android, JVM, iOS, macOS, tvOS, watchOS, Linux, Windows and the web.

Requires Kotlin 2.5, Java 21 on the JVM, and API level 24 with `jvmTarget` 21 on Android.

Since `1.0.0-alpha04` there is no Kotlin/Native target `macosX64`: Kotlin 2.5 no longer supports it. The JVM artifact still runs on Intel Macs.

Since `1.0.0-alpha05` `TdClient.create` doesn't suspend, `updatesOf` is an extension to import, and what is only for bots or for testing TDLib needs an opt-in to `TdBotsOnly` or `TdTestOnly`.

```toml
[versions]
tdlib = "@VERSION@"

[libraries]
tdlib = { module = "io.github.xephosbot:tdlib-kmp", version.ref = "tdlib" }
tdlib-client = { module = "io.github.xephosbot:tdlib-kmp-client", version.ref = "tdlib" }
```

On the web your worker needs the matching TDLib package:

```
https://github.com/td-kmp/td-pack/releases/download/v@TDLIB@/tdlib-web.tgz
```

[Getting started](https://github.com/td-kmp/tdlib-kmp#readme) · [TDLib @TDLIB@ natives](https://github.com/td-kmp/td-pack/releases/tag/v@TDLIB@) · [Maven Central](https://central.sonatype.com/artifact/io.github.xephosbot/tdlib-kmp/@VERSION@)
