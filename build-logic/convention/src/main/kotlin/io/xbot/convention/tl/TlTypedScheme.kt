package io.xbot.convention.tl

data class TlTypedScheme(
    val data: List<TlData>,
    val sealed: Map<TlSealed, List<TlSealedChild>>,
    val objects: List<TlObject>,
    val functions: List<TlFunction>
)

fun List<TlData>.typed(): TlTypedScheme {
    val sealedChildren = filterIsInstance<TlSealedChild>()
    return TlTypedScheme(
        this,
        filterIsInstance<TlSealed>().associateWith { sealed -> sealedChildren.filter { it.parentType == sealed.type } },
        filterIsInstance<TlObject>(),
        filterIsInstance<TlFunction>()
    )
}
