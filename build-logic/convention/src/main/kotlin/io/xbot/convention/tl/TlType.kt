package io.xbot.convention.tl

/** A field's type, as td_api.tl writes it. */
sealed interface TlType {
    enum class Builtin(val tl: String) : TlType {
        INT32("int32"),
        INT53("int53"),
        INT64("int64"),
        DOUBLE("double"),
        STRING("string"),
        BOOL("Bool"),
        BYTES("bytes"),
    }

    data class Object(val name: String) : TlType

    data class Vector(val element: TlType) : TlType

    companion object {
        fun of(text: String): TlType = when {
            text.startsWith("vector<") -> Vector(of(text.removeSurrounding("vector<", ">")))
            else -> Builtin.entries.find { it.tl == text } ?: Object(text)
        }
    }
}
