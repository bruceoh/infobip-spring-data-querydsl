package com.infobip.spring.data.jdbc.ksp

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

class SpringDataJdbcKspProcessor(
    private val environment: SymbolProcessorEnvironment
) : SymbolProcessor {

    private val processed = mutableSetOf<String>()

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val logger = environment.logger
        val codeGenerator = environment.codeGenerator

        val symbols = resolver.getSymbolsWithAnnotation("org.springframework.data.annotation.Id")

        val entities = symbols
            .filterIsInstance<KSPropertyDeclaration>()
            .mapNotNull { it.parentDeclaration as? KSClassDeclaration }
            .distinct()
            .filter { !processed.contains(it.qualifiedName?.asString()) }

        entities.forEach { classDecl ->
            try {
                processEntity(classDecl, resolver, codeGenerator, logger)
                processed.add(classDecl.qualifiedName?.asString() ?: "")
            } catch (e: Exception) {
                logger.error("Error processing ${classDecl.qualifiedName?.asString()}: ${e.message}", classDecl)
            }
        }

        return emptyList()
    }

    private fun processEntity(
        classDecl: KSClassDeclaration,
        resolver: Resolver,
        codeGenerator: CodeGenerator,
        logger: KSPLogger
    ) {
        val packageName = classDecl.packageName.asString()
        val className = classDecl.simpleName.asString()
        val queryClassName = "Q$className"

        logger.info("Processing entity: $packageName.$className")

        val tableName = getTableName(classDecl)
        val schemaName = getSchemaName(classDecl)

        val deps = listOfNotNull(classDecl.containingFile).toTypedArray()
        val file = codeGenerator.createNewFile(
            Dependencies(aggregating = true, *deps),
            packageName,
            queryClassName
        )

        OutputStreamWriter(file, StandardCharsets.UTF_8).use { writer ->
            writer.write("package $packageName;\n\n")

            writer.write(
                """
                import com.querydsl.core.types.Path;
                import com.querydsl.core.types.PathMetadata;
                import com.querydsl.core.types.dsl.*;
                import com.querydsl.sql.ColumnMetadata;
                import static com.querydsl.core.types.PathMetadataFactory.forVariable;
                import java.sql.Types;
                
                """.trimIndent()
            )
            writer.write("\n")

            writer.write("@javax.annotation.processing.Generated(\"${SpringDataJdbcKspProcessor::class.qualifiedName}\")\n")
            writer.write("public class $queryClassName extends com.querydsl.sql.RelationalPathBase<$className> {\n\n")

            writer.write("    private static final long serialVersionUID = 1L;\n\n")
            writer.write("    public static final $queryClassName ${className.replaceFirstChar { it.lowercase() }} = new $queryClassName(\"${className.replaceFirstChar { it.lowercase() }}\");\n\n")

            val properties = getProperties(classDecl)
            properties.forEach { prop ->
                val fieldName = prop.name
                val querydslType = getQuerydslType(prop.type)
                val creator = getQuerydslCreator(querydslType, prop.type)
                writer.write("    public final $querydslType $fieldName = $creator(\"$fieldName\");\n")
            }
            writer.write("\n")

            // Constructors
            val fullSchema = if (schemaName.isNotEmpty()) schemaName else null
            writer.write("    public $queryClassName(String variable) {\n")
            writer.write("        super($className.class, forVariable(variable), ${fullSchema?.let { "\"$it\"" } ?: "null"}, \"$tableName\");\n")
            writer.write("        addMetadata();\n")
            writer.write("    }\n\n")

            writer.write("    public $queryClassName(String variable, String schema, String table) {\n")
            writer.write("        super($className.class, forVariable(variable), schema, table);\n")
            writer.write("        addMetadata();\n")
            writer.write("    }\n\n")

            writer.write("    public $queryClassName(String variable, String schema) {\n")
            writer.write("        super($className.class, forVariable(variable), schema, \"$tableName\");\n")
            writer.write("        addMetadata();\n")
            writer.write("    }\n\n")

            writer.write("    public $queryClassName(Path<? extends $className> path) {\n")
            writer.write("        super(path.getType(), path.getMetadata(), ${fullSchema?.let { "\"$it\"" } ?: "null"}, \"$tableName\");\n")
            writer.write("        addMetadata();\n")
            writer.write("    }\n\n")

            writer.write("    public $queryClassName(PathMetadata metadata) {\n")
            writer.write("        super($className.class, metadata, ${fullSchema?.let { "\"$it\"" } ?: "null"}, \"$tableName\");\n")
            writer.write("        addMetadata();\n")
            writer.write("    }\n\n")

            // addMetadata
            writer.write("    public void addMetadata() {\n")
            properties.forEachIndexed { idx, prop ->
                val columnName = getColumnName(prop.property)
                val sqlType = getSqlType(prop.type)
                val size = if (sqlType == "Types.VARCHAR") ".withSize(255)" else ""
                writer.write("        addMetadata(${prop.name}, ColumnMetadata.named(\"$columnName\").withIndex(${idx + 1}).ofType($sqlType)$size);\n")
            }
            writer.write("    }\n")

            writer.write("}\n")
        }
    }

    private fun getTableName(classDecl: KSClassDeclaration): String {
        val tableAnnotation = classDecl.annotations.find { it.shortName.asString() == "Table" }
        if (tableAnnotation != null) {
            val value = tableAnnotation.arguments
                .find { it.name?.asString() in listOf("value", "name") }
                ?.value?.toString()
                ?.takeIf { it.isNotEmpty() }
            if (value != null) return value
        }
        return camelToSnakeCase(classDecl.simpleName.asString())
    }

    private fun getSchemaName(classDecl: KSClassDeclaration): String {
        return classDecl.annotations
            .find { it.shortName.asString() in listOf("Schema", "DefaultSchema") }
            ?.arguments?.find { it.name?.asString() == "value" }
            ?.value?.toString() ?: ""
    }

    private fun getColumnName(property: KSPropertyDeclaration): String {
        val columnAnnotation = property.annotations.find { it.shortName.asString() == "Column" }
        if (columnAnnotation != null) {
            val value = columnAnnotation.arguments
                .find { it.name?.asString() in listOf("value", "name") }
                ?.value?.toString()
                ?.takeIf { it.isNotEmpty() }
            if (value != null) return value
        }
        return camelToSnakeCase(property.simpleName.asString())
    }

    private fun camelToSnakeCase(str: String): String =
        str.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase()

    private data class PropertyInfo(
        val name: String,
        val type: KSType,
        val property: KSPropertyDeclaration
    )

    private fun getProperties(
        classDecl: KSClassDeclaration,
    ): List<PropertyInfo> {
        return classDecl.getAllProperties()
            .filter { !it.hasAnnotation("org.springframework.data.annotation.Transient") }
            .map { prop ->
                PropertyInfo(
                    name = prop.simpleName.asString(),
                    type = prop.type.resolve(),
                    property = prop
                )
            }.toList()
    }

    private fun KSPropertyDeclaration.hasAnnotation(annotationName: String): Boolean {
        return annotations.any { it.annotationType.resolve().declaration.qualifiedName?.asString() == annotationName }
    }

    private fun getQuerydslCreator(querydslType: String, type: KSType): String = when {
        querydslType.startsWith("StringPath") -> "createString"
        querydslType.startsWith("BooleanPath") -> "createBoolean"
        querydslType.startsWith("NumberPath") -> "createNumber"
        querydslType.startsWith("DateTimePath") -> "createDateTime"
        querydslType.startsWith("DatePath") -> "createDate"
        querydslType.startsWith("ComparablePath") -> "createComparable"
        else -> "createSimple"
    }

    private fun getQuerydslType(type: KSType): String = when (type.declaration.qualifiedName?.asString()) {
        "kotlin.String" -> "StringPath"
        "kotlin.Int" -> "NumberPath<Integer>"
        "kotlin.Long" -> "NumberPath<Long>"
        "kotlin.Boolean" -> "BooleanPath"
        "kotlin.Double" -> "NumberPath<Double>"
        "kotlin.Float" -> "NumberPath<Float>"
        "java.time.LocalDateTime" -> "DateTimePath<java.time.LocalDateTime>"
        "java.time.LocalDate" -> "DatePath<java.time.LocalDate>"
        "java.util.UUID" -> "ComparablePath<java.util.UUID>"
        else -> "SimplePath<${getJavaType(type)}>"
    }

    private fun getJavaType(type: KSType): String =
        when (type.declaration.qualifiedName?.asString()) {
            "kotlin.String" -> "String"
            "kotlin.Int" -> "Integer"
            "kotlin.Long" -> "Long"
            "kotlin.Boolean" -> "Boolean"
            "kotlin.Double" -> "Double"
            "kotlin.Float" -> "Float"
            "java.time.LocalDateTime" -> "java.time.LocalDateTime"
            "java.time.LocalDate" -> "java.time.LocalDate"
            "java.util.UUID" -> "java.util.UUID"
            else -> type.declaration.qualifiedName?.asString() ?: "Object"
        }

    private fun getSqlType(type: KSType): String =
        when (type.declaration.qualifiedName?.asString()) {
            "kotlin.String" -> "Types.VARCHAR"
            "kotlin.Int" -> "Types.INTEGER"
            "kotlin.Long" -> "Types.BIGINT"
            "kotlin.Boolean" -> "Types.BOOLEAN"
            "kotlin.Double" -> "Types.DOUBLE"
            "kotlin.Float" -> "Types.FLOAT"
            "java.time.LocalDateTime" -> "Types.TIMESTAMP"
            "java.time.LocalDate" -> "Types.DATE"
            "java.util.UUID" -> "Types.OTHER"
            else -> "Types.OTHER"
        }
}
