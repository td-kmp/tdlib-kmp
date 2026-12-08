package io.xbot.convention.tl

/** td_api.tl as the generator needs it: its types and its functions. */
class TlSchema(declarations: List<TlDeclaration>) {
    val functions: List<TlFunction> = declarations.filterIsInstance<TlFunction>()

    private val constructors = declarations.filterIsInstance<TlConstructor>()

    /** The types made by one constructor of their own name: classes. */
    val objects: List<TlConstructor> = constructors.filter { it.name.pascal() == it.result }

    /** Every other type with the constructors that make it: a sealed interface. */
    val classes: Map<TlClass, List<TlConstructor>> = run {
        val declared = declarations.filterIsInstance<TlClass>().associateBy { it.name }
        (constructors - objects.toSet()).groupBy { it.result }.mapKeys { (type, _) -> declared[type] ?: TlClass(type, TlDoc("")) }
    }
}

sealed interface TlDeclaration {
    val name: String
    val doc: TlDoc
}

/** `//@class`: a type that more than one constructor makes. */
data class TlClass(override val name: String, override val doc: TlDoc) : TlDeclaration

/** A line `name field:type ... = Result;`, which TL calls a combinator. */
sealed interface TlCombinator : TlDeclaration {
    val fields: List<TlField>
    val result: String
}

data class TlConstructor(
    override val name: String,
    override val fields: List<TlField>,
    override val result: String,
    override val doc: TlDoc,
) : TlCombinator

/** A combinator after `---functions---`: TDLib answers it with a [result]. */
data class TlFunction(
    override val name: String,
    override val fields: List<TlField>,
    override val result: String,
    override val doc: TlDoc,
) : TlCombinator

data class TlField(val name: String, val type: TlType, val doc: TlDoc)

fun String.pascal(): String = replaceFirstChar(Char::uppercase)

fun String.camel(): String = split('_').mapIndexed { i, part -> if (i == 0) part else part.pascal() }.joinToString("")
