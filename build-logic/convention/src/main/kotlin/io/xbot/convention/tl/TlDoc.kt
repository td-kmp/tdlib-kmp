package io.xbot.convention.tl

/** What td_api.tl says of a declaration or a field. */
@JvmInline
value class TlDoc(val text: String) {
    // "May be null" of what TDLib may send as null, "pass null" and "must be null" of what it takes as null.
    val nullable: Boolean get() = NULLABLE.containsMatchIn(text)

    val botsOnly: Boolean get() = parts().any { it.lowercase() in BOTS_ONLY }

    val testOnly: Boolean get() = parts().any { it.lowercase() == TEST_ONLY }

    /** The text as sentences, each part capitalized; the parts about nulls, bots and tests come last. */
    val sentences: String get() = parts().map(String::pascal).sortedBy(::isMark).joinToString(". ")

    // A part as a whole, not words in it: "relevant for regular users and bots only" isn't for bots only.
    private fun parts(): List<String> =
        text.split(';').map(String::trim).filter(String::isNotEmpty).flatMap { it.split(". ").map(String::trim) }
}

private fun isMark(part: String): Boolean =
    NULLABLE.containsMatchIn(part) || part.lowercase().let { it in BOTS_ONLY || it == TEST_ONLY }

private val NULLABLE = Regex("""may be null|pass null|must (always )?be null""", RegexOption.IGNORE_CASE)

private const val TEST_ONLY = "for testing only"

private val BOTS_ONLY = setOf(
    "for bots only",
    "bots only",
    "only for bots",
    "relevant for bots only",
    "only available to bots",
    "can be used only by bots",
)
