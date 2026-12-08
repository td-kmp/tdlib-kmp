package io.xbot.convention.tl

data class TlMetadata(
    val descriptions: List<String>,
    val additions: List<TlAddition>,
    val properties: List<TlProperty>
)
