package io.xbot.convention

import com.squareup.kotlinpoet.ANY
import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.BYTE_ARRAY
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.DOUBLE
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.joinToCode
import io.xbot.convention.tl.TlClass
import io.xbot.convention.tl.TlCombinator
import io.xbot.convention.tl.TlDoc
import io.xbot.convention.tl.TlField
import io.xbot.convention.tl.TlSchema
import io.xbot.convention.tl.TlType
import io.xbot.convention.tl.camel
import io.xbot.convention.tl.parseTlSchema
import io.xbot.convention.tl.pascal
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
        val tl = parseTlSchema(schema.singleFile.readText())
        val root = outputDirectory.get().asFile.apply { deleteRecursively() }
        TdApiFiles(tl, packageName.get()).all().forEach { it.writeTo(root) }
    }
}

private val BYTES = TlType.Builtin.BYTES

private class TdApiFiles(private val tl: TlSchema, private val pkg: String) {

    private val tdObject = ClassName(pkg, "TdObject")
    private val tdFunction = ClassName(pkg, "TdFunction")
    private val serializable = ClassName("kotlinx.serialization", "Serializable")
    private val serialName = ClassName("kotlinx.serialization", "SerialName")
    private val tdBotsOnly = ClassName(pkg, "TdBotsOnly")
    private val tdTestOnly = ClassName(pkg, "TdTestOnly")

    // TDLib takes bytes as base64, which TdBytesSerializer writes.
    private val bytes = BYTE_ARRAY.copy(
        annotations = listOf(
            AnnotationSpec.builder(serializable).addMember("%T::class", ClassName(pkg, "TdBytesSerializer")).build(),
        ),
    )

    fun all(): List<FileSpec> = buildList {
        add(file("TdObject", listOf(baseObject(), baseFunction())))
        tl.classes.forEach { (sealed, constructors) ->
            val supertype = ClassName(pkg, sealed.name)
            // A constructor of a type for bots only is one too.
            val types = constructors.map { combinator(it, supertype, inherited = sealed.doc) }
            add(file(sealed.name, listOf(sealedInterface(sealed)) + types))
        }
        tl.objects.forEach { add(file(it.result, listOf(combinator(it, supertype = tdObject)))) }
        // One file per first letter keeps ~900 functions to a few dozen files.
        tl.functions.groupBy { it.name.first().uppercaseChar() }.forEach { (letter, functions) ->
            val types = functions.map { combinator(it, supertype = tdFunction.parameterizedBy(ClassName(pkg, it.result))) }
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

    private fun sealedInterface(sealed: TlClass): TypeSpec =
        TypeSpec.interfaceBuilder(sealed.name)
            .addModifiers(KModifier.SEALED)
            .addDoc(sealed.doc, fields = emptyList())
            .addAnnotations(sealed.doc.markers().map { AnnotationSpec.builder(it).build() })
            .addAnnotation(serializable)
            .addSuperinterface(tdObject)
            .build()

    private fun combinator(combinator: TlCombinator, supertype: TypeName, inherited: TlDoc? = null): TypeSpec {
        val name = combinator.name.pascal()
        val fields = combinator.fields
        val markers = (combinator.doc.markers() + inherited?.markers().orEmpty()).distinct()
        val type = if (fields.isEmpty()) TypeSpec.objectBuilder(name) else TypeSpec.classBuilder(name)
        type.addModifiers(KModifier.DATA)
            .addDoc(combinator.doc, fields)
            .addAnnotations(markers.map { AnnotationSpec.builder(it).build() })
            .addAnnotation(serializable)
            .addAnnotation(serialName(combinator.name))
            .addSuperinterface(supertype)
        if (fields.isNotEmpty()) {
            val parameters = FunSpec.constructorBuilder()
            fields.forEach { field ->
                val propertyName = field.name.camel()
                val propertyType = field.typeName()
                val parameter = ParameterSpec.builder(propertyName, propertyType)
                field.default()?.let { parameter.defaultValue(it) }
                parameters.addParameter(parameter.build())

                val property = PropertySpec.builder(propertyName, propertyType).initializer("%N", propertyName)
                    .addAnnotations(field.doc.markers().map { AnnotationSpec.builder(it).build() })
                if (propertyName != field.name) property.addAnnotation(serialName(field.name))
                type.addProperty(property.build())
            }
            type.primaryConstructor(parameters.build())
            if (fields.any { it.type.holdsBytes() }) type.addContentEquality(ClassName(pkg, name), fields, markers)
        }
        return type.build()
    }

    // A data class compares arrays by reference: one with bytes compares them by content instead.
    private fun TypeSpec.Builder.addContentEquality(type: ClassName, fields: List<TlField>, markers: List<ClassName>) {
        // They read every field, those for bots only too.
        val optIn = (fields.flatMap { it.doc.markers() }.distinct() - markers.toSet()).takeIf { it.isNotEmpty() }?.let { used ->
            AnnotationSpec.builder(ClassName("kotlin", "OptIn"))
                .addMember(used.joinToString { "%T::class" }, *used.toTypedArray())
                .build()
        }
        val equal = fields.map { field ->
            val name = field.name.camel()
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
            val name = field.name.camel()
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

    private fun TlType.holdsBytes(): Boolean = this == BYTES || (this is TlType.Vector && element == BYTES)

    private fun serialName(name: String): AnnotationSpec = AnnotationSpec.builder(serialName).addMember("%S", name).build()

    private fun TlField.typeName(): TypeName {
        val nullable = doc.nullable
        check(!nullable || type is TlType.Object || (type is TlType.Vector && type.element is TlType.Object)) {
            "$name is documented as nullable, but only objects and their vectors' elements can be"
        }
        return type.typeName(nullable)
    }

    // TDLib never sends a null vector, only null elements in one: a nullable vector's elements are.
    private fun TlType.typeName(nullable: Boolean): TypeName = when (this) {
        TlType.Builtin.INT32 -> INT
        // TDLib writes int64 as a string; kotlinx reads that into Long, and TDLib accepts the number back.
        TlType.Builtin.INT53, TlType.Builtin.INT64 -> LONG
        TlType.Builtin.DOUBLE -> DOUBLE
        TlType.Builtin.STRING -> STRING
        TlType.Builtin.BOOL -> BOOLEAN
        TlType.Builtin.BYTES -> bytes
        is TlType.Object -> ClassName(pkg, name.pascal()).copy(nullable = nullable)
        is TlType.Vector -> LIST.parameterizedBy(element.typeName(nullable))
    }

    /** No default for a non-nullable object: TDLib never omits one. */
    private fun TlField.default(): CodeBlock? = when (type) {
        TlType.Builtin.INT32 -> CodeBlock.of("0")
        TlType.Builtin.INT53, TlType.Builtin.INT64 -> CodeBlock.of("0L")
        TlType.Builtin.DOUBLE -> CodeBlock.of("0.0")
        TlType.Builtin.STRING -> CodeBlock.of("%S", "")
        TlType.Builtin.BOOL -> CodeBlock.of("false")
        TlType.Builtin.BYTES -> CodeBlock.of("%T(0)", BYTE_ARRAY)
        is TlType.Vector -> CodeBlock.of("%M()", MemberName("kotlin.collections", "emptyList"))
        is TlType.Object -> if (doc.nullable) CodeBlock.of("null") else null
    }

    private fun TlDoc.markers(): List<ClassName> = listOfNotNull(tdBotsOnly.takeIf { botsOnly }, tdTestOnly.takeIf { testOnly })

    // Not "addKdoc": TypeSpec.Builder has addKdoc(format, vararg args), which would win and read the text as a format.
    private fun TypeSpec.Builder.addDoc(doc: TlDoc, fields: List<TlField>): TypeSpec.Builder {
        val lines = buildList {
            doc.sentences.takeIf(String::isNotEmpty)?.let(::add)
            fields.forEach { field -> field.doc.sentences.takeIf(String::isNotEmpty)?.let { add("@property ${field.name.camel()} $it") } }
        }
        return if (lines.isEmpty()) this else addKdoc("%L", lines.joinToString("\n"))
    }
}
