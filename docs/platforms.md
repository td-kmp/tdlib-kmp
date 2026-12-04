# Platforms

## Android

The AAR contains TDLib for `arm64-v8a`, `armeabi-v7a`, `x86_64` and `x86`, and the R8 rules it needs.

Compile with `jvmTarget` 21. The library is Java 21 bytecode, and Kotlin does not inline it into a lower target: a call of `updatesOf` fails with "Cannot inline bytecode built with JVM target 21".

## JVM

TDLib comes from `tdlib-kmp-jvm-runtime`, a transitive dependency, for macOS, Linux and Windows on x64 and arm64.

The library needs Java 21 to run and, as on Android, `jvmTarget` 21.

### One platform instead of six

By default the runtime classpath gets the libraries of all six platforms, 8–10 MB each. To keep one, name it:

```kotlin
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily

configurations.named("jvmRuntimeClasspath") {
    attributes {
        attribute(OperatingSystemFamily.OPERATING_SYSTEM_ATTRIBUTE, objects.named(OperatingSystemFamily.MACOS))
        attribute(MachineArchitecture.ARCHITECTURE_ATTRIBUTE, objects.named(MachineArchitecture.ARM64))
    }
}
```

The values are `MACOS`, `LINUX` or `WINDOWS`, and `ARM64` or `X86_64`.

### Where the library is loaded from

In this order:

1. The directory in the `tdlib.library.path` system property, if it is set.
2. The `lib` directory of the Java runtime (`bin` on Windows), if the library is there: for an image made with `jlink` or `jpackage`.
3. The classpath. The library is extracted once into a cache directory: `tdlib.cache.dir` if set, otherwise `~/Library/Caches/tdlib-kmp` on macOS, `%LOCALAPPDATA%\tdlib-kmp` on Windows, and `$XDG_CACHE_HOME/tdlib-kmp` or `~/.cache/tdlib-kmp` on Linux.

The file is `libtdjsonjava.dylib`, `libtdjsonjava.so` or `tdjsonjava.dll`.

## Kotlin/Native

Nothing to set up. TDLib, with OpenSSL and zlib, is linked statically into your binary.

On watchOS, TDLib reaches Telegram over HTTP only and cannot use a proxy: the system gives applications no raw sockets there.
