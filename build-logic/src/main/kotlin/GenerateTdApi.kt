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
        val tl = parseTlSchema(schema.singleFile)
        val root = outputDirectory.get().asFile.apply { deleteRecursively() }
        TdApiFiles(tl, packageName.get()).all().forEach { it.writeTo(root) }
    }
}

private class TdApiFiles(private val tl: TlSchema, private val pkg: String) {

    private val tdObject = ClassName(pkg, "TdObject")
    private val tdFunction = ClassName(pkg, "TdFunction")
    private val serializable = ClassName("kotlinx.serialization", "Serializable")
    private val serialName = ClassName("kotlinx.serialization", "SerialName")

    // TDLib takes bytes as base64, which TdBytesSerializer writes.
    private val bytes = BYTE_ARRAY.copy(
        annotations = listOf(
            AnnotationSpec.builder(serializable).addMember("%T::class", ClassName(pkg, "TdBytesSerializer")).build(),
        ),
    )

    fun all(): List<FileSpec> = buildList {
        add(file("TdObject", listOf(baseObject(), baseFunction())))
        tl.constructorsByType.forEach { (type, constructors) ->
            val types = if (tl.isConcrete(type)) {
                listOf(constructor(constructors.single(), supertype = tdObject))
            } else {
                listOf(abstractType(type)) + constructors.map { constructor(it, supertype = ClassName(pkg, type)) }
            }
            add(file(type, types))
        }
        // One file per first letter keeps ~900 functions to a few dozen files.
        tl.functions.groupBy { it.name.first().uppercaseChar() }.forEach { (letter, functions) ->
            val types = functions.map { constructor(it, supertype = tdFunction.parameterizedBy(ClassName(pkg, it.result))) }
            add(file("Functions$letter", types))
        }
    }

    private fun file(name: String, types: List<TypeSpec>): FileSpec =
        FileSpec.builder(pkg, name)
            .indent("    ")
            .addFileComment("Generated from td_api.tl by :build-logic GenerateTdApi. Do not edit.")
            .addAnnotation(
                AnnotationSpec.builder(Suppress::class)
                    .addMember("%S, %S, %S", "ArrayInDataClass", "RedundantVisibilityModifier", "unused")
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

    private fun abstractType(type: String): TypeSpec =
        TypeSpec.interfaceBuilder(type)
            .addModifiers(KModifier.SEALED)
            .addDoc(tl.classDocs[type].orEmpty(), fields = emptyList())
            .addAnnotation(serializable)
            .addSuperinterface(tdObject)
            .build()

    private fun constructor(c: TlConstructor, supertype: TypeName): TypeSpec {
        val name = c.name.pascal()
        val type = if (c.fields.isEmpty()) TypeSpec.objectBuilder(name) else TypeSpec.classBuilder(name)
        type.addModifiers(KModifier.DATA)
            .addDoc(c.doc, c.fields)
            .addAnnotation(serializable)
            .addAnnotation(serialName(c.name))
            .addSuperinterface(supertype)
        if (c.fields.isNotEmpty()) {
            val parameters = FunSpec.constructorBuilder()
            c.fields.forEach { field ->
                val propertyName = field.name.camel()
                val propertyType = kotlinType(field.type).copy(nullable = field.nullable)
                val parameter = ParameterSpec.builder(propertyName, propertyType)
                default(field)?.let { parameter.defaultValue(it) }
                parameters.addParameter(parameter.build())

                val property = PropertySpec.builder(propertyName, propertyType).initializer("%N", propertyName)
                if (propertyName != field.name) property.addAnnotation(serialName(field.name))
                type.addProperty(property.build())
            }
            type.primaryConstructor(parameters.build())
        }
        return type.build()
    }

    private fun serialName(name: String): AnnotationSpec = AnnotationSpec.builder(serialName).addMember("%S", name).build()

    private fun kotlinType(type: TlType): TypeName = when (type) {
        is TlType.Builtin -> when (type.name) {
            "int32" -> INT
            // TDLib writes int64 as a string; kotlinx reads that into Long, and TDLib accepts the number back.
            "int53", "int64" -> LONG
            "double" -> DOUBLE
            "string" -> STRING
            "bytes" -> bytes
            "Bool" -> BOOLEAN
            else -> error("Unknown builtin ${type.name}")
        }
        is TlType.Ref -> ClassName(pkg, type.name.pascal())
        is TlType.Vector -> LIST.parameterizedBy(kotlinType(type.element))
    }

    /** No default for a non-nullable object: TDLib never omits one. */
    private fun default(field: TlField): CodeBlock? {
        if (field.nullable) return CodeBlock.of("null")
        return when (val type = field.type) {
            is TlType.Builtin -> when (type.name) {
                "int32" -> CodeBlock.of("0")
                "int53", "int64" -> CodeBlock.of("0L")
                "double" -> CodeBlock.of("0.0")
                "string" -> CodeBlock.of("%S", "")
                "bytes" -> CodeBlock.of("%T(0)", BYTE_ARRAY)
                "Bool" -> CodeBlock.of("false")
                else -> error("Unknown builtin ${type.name}")
            }
            is TlType.Vector -> CodeBlock.of("%M()", MemberName("kotlin.collections", "emptyList"))
            is TlType.Ref -> null
        }
    }

    // Not "addKdoc": TypeSpec.Builder has addKdoc(format, vararg args), which would win and read the text as a format.
    private fun TypeSpec.Builder.addDoc(description: String, fields: List<TlField>): TypeSpec.Builder {
        val lines = buildList {
            if (description.isNotEmpty()) add(description)
            fields.filter { it.doc.isNotEmpty() }.forEach { add("@property ${it.name.camel()} ${it.doc}") }
        }
        return if (lines.isEmpty()) this else addKdoc("%L", lines.joinToString("\n"))
    }
}
