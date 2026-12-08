package io.xbot.convention.tl

import io.xbot.convention.tl.parser.*

data class TlScheme(val data: List<TlData>)

fun ByteArray.parseScheme(): TlScheme = TlScheme(readTlScheme().parseTlData())
