package io.xbot.convention

import com.squareup.kotlinpoet.ANY
import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.BYTE_ARRAY
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.joinToCode
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import io.xbot.convention.tl.TlAddition
import io.xbot.convention.tl.TlArrayType
import io.xbot.convention.tl.TlByteType
import io.xbot.convention.tl.TlClass
import io.xbot.convention.tl.TlMetadata
import io.xbot.convention.tl.TlPrimitiveType
import io.xbot.convention.tl.TlProperty
import io.xbot.convention.tl.TlRefType
import io.xbot.convention.tl.TlSealed
import io.xbot.convention.tl.TlType
import io.xbot.convention.tl.TlTypedScheme
import io.xbot.convention.tl.capitalized
import io.xbot.convention.tl.decapitalized
import io.xbot.convention.tl.parseScheme
import io.xbot.convention.tl.typed

/** kotlinx.serialization DTOs for every td_api.tl type and function. */
@CacheableTask
abstract class GenerateTdApi : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val schema: ConfigurableFileCollection

    @get:Input
    abstract val packageName: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val tl = schema.singleFile.readBytes().parseScheme().data.typed()
        val root = outputDirectory.get().asFile.apply { deleteRecursively() }
        TdApiFiles(tl, packageName.get()).all().forEach { it.writeTo(root) }
    }
}

private val BYTES = TlArrayType(TlByteType)

private class TdApiFiles(private val tl: TlTypedScheme, private val pkg: String) {

    private val tdObject = ClassName(pkg, "TdObject")
    private val tdFunction = ClassName(pkg, "TdFunction")
    private val serializable = ClassName("kotlinx.serialization", "Serializable")
    private val serialName = ClassName("kotlinx.serialization", "SerialName")
    private val botsOnly = ClassName(pkg, "TdBotsOnly")
    private val testOnly = ClassName(pkg, "TdTestOnly")

    // TDLib takes bytes as base64, which TdBytesSerializer writes.
    private val bytes = BYTE_ARRAY.copy(
        annotations = listOf(
            AnnotationSpec.builder(serializable).addMember("%T::class", ClassName(pkg, "TdBytesSerializer")).build(),
        ),
    )

    fun all(): List<FileSpec> = buildList {
        add(file("TdObject", listOf(baseObject(), baseFunction())))
        tl.sealed.forEach { (sealed, children) ->
            val supertype = ClassName(pkg, sealed.type)
            // A child of a type for bots only is one too.
            val types = children.map { constructor(it, supertype, inherited = sealed.metadata.additions) }
            add(file(sealed.type, listOf(abstractType(sealed)) + types))
        }
        tl.objects.forEach { add(file(it.type, listOf(constructor(it, supertype = tdObject)))) }
        // One file per first letter keeps ~900 functions to a few dozen files.
        tl.functions.groupBy { it.type.first() }.forEach { (letter, functions) ->
            val types = functions.map { constructor(it, supertype = tdFunction.parameterizedBy(ClassName(pkg, it.returnType))) }
            add(file("Functions$letter", types))
        }
    }

    private fun file(name: String, types: List<TypeSpec>): FileSpec =
        FileSpec.builder(pkg, name)
            .indent("    ")
            .addFileComment("Generated from td_api.tl by :build-logic GenerateTdApi. Do not edit.")
            .addAnnotation(
                AnnotationSpec.builder(Suppress::class)
                    .addMember("%S, %S", "RedundantVisibilityModifier", "unused")
                    .build(),
            )
            .addTypes(types)
            .build()

    private fun baseObject(): TypeSpec =
        TypeSpec.interfaceBuilder(tdObject)
            .addModifiers(KModifier.SEALED)
            .addAnnotation(serializable)
            .build()

    private fun baseFunction(): TypeSpec =
        TypeSpec.interfaceBuilder(tdFunction)
            .addModifiers(KModifier.SEALED)
            .addKdoc("A TDLib function; [R] is the object TDLib answers with.")
            .addAnnotation(serializable)
            .addTypeVariable(TypeVariableName("R", tdObject, variance = KModifier.OUT))
            .build()

    private fun abstractType(sealed: TlSealed): TypeSpec =
        TypeSpec.interfaceBuilder(sealed.type)
            .addModifiers(KModifier.SEALED)
            .addDoc(sealed.metadata)
            .addAnnotations(sealed.metadata.additions.optInMarkers().map { AnnotationSpec.builder(it).build() })
            .addAnnotation(serializable)
            .addSuperinterface(tdObject)
            .build()

    private fun constructor(data: TlClass, supertype: TypeName, inherited: List<TlAddition> = emptyList()): TypeSpec {
        val properties = data.metadata.properties
        val markers = (data.metadata.additions + inherited).optInMarkers()
        val type = if (properties.isEmpty()) TypeSpec.objectBuilder(data.type) else TypeSpec.classBuilder(data.type)
        type.addModifiers(KModifier.DATA)
            .addDoc(data.metadata)
            .addAnnotations(markers.map { AnnotationSpec.builder(it).build() })
            .addAnnotation(serializable)
            .addAnnotation(serialName(data.type.decapitalized()))
            .addSuperinterface(supertype)
        if (properties.isNotEmpty()) {
            val parameters = FunSpec.constructorBuilder()
            properties.forEach { property ->
                val propertyName = property.name.snakeToCamel()
                val propertyType = property.className()
                val parameter = ParameterSpec.builder(propertyName, propertyType)
                property.default()?.let { parameter.defaultValue(it) }
                parameters.addParameter(parameter.build())

                val spec = PropertySpec.builder(propertyName, propertyType).initializer("%N", propertyName)
                    .addAnnotations(property.additions.optInMarkers().map { AnnotationSpec.builder(it).build() })
                if (propertyName != property.name) spec.addAnnotation(serialName(property.name))
                type.addProperty(spec.build())
            }
            type.primaryConstructor(parameters.build())
            if (properties.any { it.type.holdsBytes() }) type.addContentEquality(ClassName(pkg, data.type), properties, markers)
        }
        return type.build()
    }

    // A data class compares arrays by reference: one with bytes compares them by content instead.
    private fun TypeSpec.Builder.addContentEquality(type: ClassName, fields: List<TlProperty>, markers: List<ClassName>) {
        // They read every field, those for bots only too.
        val optIn = (fields.flatMap { it.additions }.optInMarkers() - markers.toSet()).takeIf { it.isNotEmpty() }?.let { used ->
            AnnotationSpec.builder(ClassName("kotlin", "OptIn"))
                .addMember(used.joinToString { "%T::class" }, *used.toTypedArray())
                .build()
        }
        val equal = fields.map { field ->
            val name = field.name.snakeToCamel()
            when {
                field.type == BYTES -> CodeBlock.of("this.%N.contentEquals(other.%N)", name, name)
                field.type.holdsBytes() -> CodeBlock.of(
                    "this.%N.size == other.%N.size && this.%N.indices.all { this.%N[it].contentEquals(other.%N[it]) }",
                    name, name, name, name, name,
                )
                else -> CodeBlock.of("this.%N == other.%N", name, name)
            }
        }
        val hashes = fields.map { field ->
            val name = field.name.snakeToCamel()
            when {
                field.type == BYTES -> CodeBlock.of("this.%N.contentHashCode()", name)
                field.type.holdsBytes() -> CodeBlock.of("this.%N.fold(1) { hash, bytes -> 31 * hash + bytes.contentHashCode() }", name)
                else -> CodeBlock.of("this.%N.hashCode()", name)
            }
        }
        addFunction(
            FunSpec.builder("equals")
                .apply { optIn?.let(::addAnnotation) }
                .addModifiers(KModifier.OVERRIDE)
                .addParameter("other", ANY.copy(nullable = true))
                .returns(BOOLEAN)
                .addStatement("return this === other || other is %T && %L", type, equal.joinToCode(" && "))
                .build(),
        )
        val hashCode = FunSpec.builder("hashCode").apply { optIn?.let(::addAnnotation) }.addModifiers(KModifier.OVERRIDE).returns(INT)
        if (hashes.size == 1) {
            hashCode.addStatement("return %L", hashes.single())
        } else {
            hashCode.addStatement("var result = %L", hashes.first())
            hashes.drop(1).forEach { hashCode.addStatement("result = 31 * result + %L", it) }
            hashCode.addStatement("return result")
        }
        addFunction(hashCode.build())
    }

    private fun TlType.holdsBytes(): Boolean = this == BYTES || (this is TlArrayType && type == BYTES)

    private fun serialName(name: String): AnnotationSpec = AnnotationSpec.builder(serialName).addMember("%S", name).build()

    private val TlProperty.nullable: Boolean get() = additions.any { it is TlAddition.Nullable }

    private val TlType.isObject: Boolean get() = this is TlRefType && kotlinType != "String"

    private fun TlProperty.className(): TypeName {
        check(!nullable || type.isObject || (type is TlArrayType && type.type.isObject)) {
            "$name is documented as nullable, but only objects and their vectors' elements can be"
        }
        return type.className(nullable)
    }

    // TDLib never sends a null vector, only null elements in one: a nullable vector's elements are.
    private fun TlType.className(nullable: Boolean): TypeName = when (this) {
        // int53 and int64 are Long: TDLib writes int64 as a string, kotlinx reads that into Long, and TDLib accepts the number back.
        is TlPrimitiveType -> ClassName("kotlin", kotlinType)
        is TlRefType -> when (kotlinType) {
            "String" -> STRING
            else -> ClassName(pkg, kotlinType).copy(nullable = nullable)
        }
        is TlArrayType -> when (type) {
            TlByteType -> bytes
            else -> LIST.parameterizedBy(type.className(nullable))
        }
    }

    /** No default for a non-nullable object: TDLib never omits one. */
    private fun TlProperty.default(): CodeBlock? = when (val type = type) {
        is TlPrimitiveType -> CodeBlock.of(type.default)
        is TlRefType -> when {
            type.kotlinType == "String" -> CodeBlock.of("%S", "")
            nullable -> CodeBlock.of("null")
            else -> null
        }
        is TlArrayType -> when (type.type) {
            TlByteType -> CodeBlock.of("%T(0)", BYTE_ARRAY)
            else -> CodeBlock.of("%M()", MemberName("kotlin.collections", "emptyList"))
        }
    }

    // Not "addKdoc": TypeSpec.Builder has addKdoc(format, vararg args), which would win and read the text as a format.
    private fun TypeSpec.Builder.addDoc(metadata: TlMetadata): TypeSpec.Builder {
        val lines = buildList {
            sentences(metadata.descriptions, metadata.additions)?.let(::add)
            metadata.properties.forEach { property ->
                sentences(property.descriptions, property.additions)?.let { add("@property ${property.name.snakeToCamel()} $it") }
            }
        }
        return if (lines.isEmpty()) this else addKdoc("%L", lines.joinToString("\n"))
    }

    private fun sentences(descriptions: List<String>, additions: List<TlAddition>): String? =
        (descriptions + additions.strings()).joinToString(". ").ifEmpty { null }

    private fun List<TlAddition>.optInMarkers(): List<ClassName> = listOfNotNull(
        botsOnly.takeIf { any { it is TlAddition.BotsOnly } },
        testOnly.takeIf { any { it is TlAddition.TestOnly } },
    )

    private fun List<TlAddition>.strings(): List<String> =
        filterIsInstance<TlAddition.WithMessage>().mapNotNull(TlAddition.WithMessage::message)
}

private fun String.snakeToCamel(): String = split("_").joinToString("") { it.capitalized() }.decapitalized()
