package io.xbot.convention.tl

import io.xbot.convention.tl.TlAddition.*

sealed class TlAddition {
    interface WithMessage {
        val message: String?
    }

    data class Nullable(override val message: String? = null) : TlAddition(), WithMessage {
        override fun toString(): String = "Nullable" + (message?.let { " - $it" } ?: "")
    }

    data class BotsOnly(override val message: String) : TlAddition(), WithMessage {
        override fun toString(): String = "BotsOnly - $message"
    }

    data class TestOnly(override val message: String) : TlAddition(), WithMessage {
        override fun toString(): String = "TestOnly - $message"
    }

    data class Documentation(override val message: String) : TlAddition(), WithMessage {
        override fun toString(): String = "Documentation - ${message.capitalized()}"
    }
}

// td_api.tl says "may be null" of what TDLib may send as null, "pass null" and "must be null" of what it takes as null.
private val nullable = Regex("""may be null|pass null|must (always )?be null""", RegexOption.IGNORE_CASE)

@Suppress("FunctionName")
fun TlAddition(addition: String): TlAddition = when (addition.lowercase()) {
    "for bots only",
    "bots only",
    "only for bots",
    "relevant for bots only",
    "only available to bots",
    "can be used only by bots" -> BotsOnly(addition)
    "for testing only"         -> TestOnly(addition)
    else                       -> when {
        nullable.containsMatchIn(addition) -> Nullable(addition)
        else                               -> Documentation(addition)
    }
}
