package io.xbot.convention.tl

fun parseTlSchema(text: String): TlSchema = text.lines()
    .map(String::trim)
    // td_api.tl declares the built-in types before its first comment.
    .dropWhile { !it.startsWith("//") }
    .joinContinuations()
    .toDeclarations()
    .let(::TlSchema)

private const val FUNCTIONS = "---functions---"
private val CLASS = Regex("""//@class (\w+) @description (.*)""")
private val COMBINATOR = Regex("""(\w+)((?:\s+\w+:[\w<>]+)*)\s*=\s*(\w+);""")

// A "//-" line continues the line before it, a "//@class" one too.
private fun List<String>.joinContinuations(): List<String> = buildList {
    for (line in this@joinContinuations) {
        if (line.startsWith("//-") && isNotEmpty()) set(lastIndex, "${last()} ${line.removePrefix("//-").trim()}") else add(line)
    }
}

private fun List<String>.toDeclarations(): List<TlDeclaration> = buildList {
    var functions = false
    val comment = StringBuilder()
    for (line in this@toDeclarations) {
        when {
            line == FUNCTIONS -> functions = true
            line.startsWith("//@class ") -> add(tlClass(line))
            line.startsWith("//@") -> comment.append(' ').append(line.removePrefix("//"))
            line.isEmpty() || line.startsWith("//") -> Unit
            else -> {
                add(combinator(line, comment.toString(), functions))
                comment.clear()
            }
        }
    }
}

private fun tlClass(line: String): TlClass {
    val (name, description) = CLASS.matchEntire(line)?.destructured ?: error("Cannot parse TL line: $line")
    return TlClass(name, TlDoc(description))
}

private fun combinator(line: String, comment: String, function: Boolean): TlCombinator {
    val (name, declared, result) = COMBINATOR.matchEntire(line)?.destructured ?: error("Cannot parse TL line: $line")
    val types = declared.split(' ').filter(String::isNotEmpty).associate { it.substringBefore(':') to it.substringAfter(':') }
    val tags = comment.tags(types.keys)
    val fields = types.map { (field, type) ->
        // "@description" is the combinator's, so a field named description has "@param_description".
        val doc = tags["param_$field"] ?: tags[field].takeIf { field != "description" }
        TlField(field, TlType.of(type), TlDoc(doc.orEmpty()))
    }
    val doc = TlDoc(tags["description"].orEmpty())
    return if (function) TlFunction(name, fields, result, doc) else TlConstructor(name, fields, result, doc)
}

// Only "@description" and the combinator's own fields open a tag: the text has "@username" and the like too.
private fun String.tags(fields: Set<String>): Map<String, String> {
    val keys = listOf("description") + fields.flatMap { listOf(it, "param_$it") }
    val opening = Regex("""(?:^|\s)@(${keys.joinToString("|") { Regex.escape(it) }})\s""")
    val tags = opening.findAll(this).toList()
    return tags.mapIndexed { i, tag ->
        val end = tags.getOrNull(i + 1)?.range?.first ?: length
        tag.groupValues[1] to substring(tag.range.last + 1, end).trim()
    }.toMap()
}
