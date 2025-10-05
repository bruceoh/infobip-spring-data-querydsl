package com.infobip.spring.data.jdbc.ksp


import com.google.devtools.ksp.impl.KotlinSymbolProcessing
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspIncremental
import com.tschuchort.compiletesting.symbolProcessorProviders
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File

@OptIn(ExperimentalCompilerApi::class)
class SpringDataJdbcKspProcessorTest {
    @Test
    fun `should generate Q-class for simple entity with Id annotation`() {
        val source = SourceFile.kotlin(
            "Person.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id

            data class Person(
                @Id val id: Long,
                val name: String,
                val age: Int
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result, "Compilation should succeed")

        val text = readKspGeneratedBySimpleName(result, "QPerson")
        assertNotNull(text, "QPerson should be generated")
        text!!

        assertTrue(text.contains("class QPerson ") || text.contains("class QPerson("), "Should declare QPerson class")
        assertTrue(
            text.contains("NumberPath<Long> id") ||
                    text.contains("NumberPath<java.lang.Long> id") ||
                    text.contains("NumberPath<kotlin.Long> id"),
            "Should have id field"
        )
        assertTrue(text.contains("StringPath name"), "Should have name field")
        assertTrue(
            text.contains("NumberPath<Integer> age") ||
                    text.contains("NumberPath<java.lang.Integer> age") ||
                    text.contains("NumberPath<kotlin.Int> age"),
            "Should have age field"
        )
        assertTrue(
            text.contains("public static final QPerson person") ||
                    text.contains("val person: QPerson") ||
                    text.contains("public static QPerson person"),
            "Should have static instance"
        )
    }

    @Test
    fun `should respect @Table annotation for table name`() {
        val source = SourceFile.kotlin(
            "User.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id
            import org.springframework.data.relational.core.mapping.Table

            @Table("users")
            data class User(
                @Id val id: Long,
                val username: String
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QUser")
        assertNotNull(text)
        assertTrue(text!!.contains("\"users\""), "Should use custom table name from @Table annotation")
    }

    @Test
    fun `should respect @Column annotation for column name`() {
        val source = SourceFile.kotlin(
            "Product.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id
            import org.springframework.data.relational.core.mapping.Column

            data class Product(
                @Id val id: Long,
                @Column("product_name") val name: String,
                @Column("product_price") val price: Double
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QProduct")
        assertNotNull(text)
        assertTrue(text!!.contains("\"product_name\""), "Should use custom column name")
        assertTrue(text.contains("\"product_price\""), "Should use custom column name")
    }

    @Test
    fun `should use snake_case for table name by default`() {
        val source = SourceFile.kotlin(
            "OrderItem.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id

            data class OrderItem(
                @Id val id: Long,
                val productId: Long
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QOrderItem")
        assertNotNull(text)
        assertTrue(text!!.contains("\"order_item\""), "Should convert OrderItem to order_item")
    }

    @Test
    fun `should use snake_case for column names by default`() {
        val source = SourceFile.kotlin(
            "Customer.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id

            data class Customer(
                @Id val customerId: Long,
                val firstName: String,
                val lastName: String
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QCustomer")
        assertNotNull(text)
        assertTrue(text!!.contains("\"customer_id\""), "Should convert customerId to customer_id")
        assertTrue(text.contains("\"first_name\""), "Should convert firstName to first_name")
        assertTrue(text.contains("\"last_name\""), "Should convert lastName to last_name")
    }

    @Test
    fun `should ignore @Transient fields`() {
        val source = SourceFile.kotlin(
            "Account.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id
            import org.springframework.data.annotation.Transient

            data class Account(
                @Id val id: Long,
                val balance: Double,
                @Transient val temporaryData: String = ""
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QAccount")
        assertNotNull(text)
        text!!

        assertTrue(
            text.contains("NumberPath<Double> balance") ||
                    text.contains("NumberPath<java.lang.Double> balance") ||
                    text.contains("NumberPath<kotlin.Double> balance"),
            "Should have balance field"
        )
        assertFalse(text.contains("temporaryData"), "Should not have transient field")
    }

    @Test
    fun `should support various data types`() {
        val source = SourceFile.kotlin(
            "ComplexEntity.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id
            import java.time.LocalDate
            import java.time.LocalDateTime
            import java.util.UUID

            data class ComplexEntity(
                @Id val id: Long,
                val name: String,
                val count: Int,
                val price: Double,
                val active: Boolean,
                val createdAt: LocalDateTime,
                val birthDate: LocalDate,
                val uuid: UUID
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QComplexEntity")
        assertNotNull(text)
        text!!

        assertTrue(text.contains("StringPath name"), "String")
        assertTrue(text.contains("BooleanPath active"), "Boolean")
        assertTrue(
            text.contains("NumberPath<Long> id") ||
                    text.contains("NumberPath<java.lang.Long> id") ||
                    text.contains("NumberPath<kotlin.Long> id"),
            "Long"
        )
        assertTrue(
            text.contains("NumberPath<Integer> count") ||
                    text.contains("NumberPath<java.lang.Integer> count") ||
                    text.contains("NumberPath<kotlin.Int> count"),
            "Int"
        )
        assertTrue(
            text.contains("NumberPath<Double> price") ||
                    text.contains("NumberPath<java.lang.Double> price") ||
                    text.contains("NumberPath<kotlin.Double> price"),
            "Double"
        )
        assertTrue(text.contains("DateTimePath<java.time.LocalDateTime> createdAt"), "LocalDateTime")
        assertTrue(text.contains("DatePath<java.time.LocalDate> birthDate"), "LocalDate")
        assertTrue(
            text.contains("ComparablePath<java.util.UUID> uuid") ||
                    text.contains("ComparablePath<java.util.UUID> uuid"),
            "UUID"
        )
    }

    @Test
    fun `should support @Schema annotation`() {
        val schemaStub =
            SourceFile.kotlin(
                "Schema.kt",
                """
                package com.infobip.spring.data.jdbc.annotation.processor
                @Target(AnnotationTarget.CLASS)
                @Retention(AnnotationRetention.RUNTIME)
                annotation class Schema(val value: String)
                """.trimIndent()
            )

        val source = SourceFile.kotlin(
            "SchemaEntity.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id
            import com.infobip.spring.data.jdbc.annotation.processor.Schema

            @Schema("custom_schema")
            data class SchemaEntity(
                @Id val id: Long,
                val name: String
            )
            """.trimIndent()
        )

        val inputs = arrayOf(schemaStub, source)
        val result = compileKsp(*inputs)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QSchemaEntity")
        assertNotNull(text)
        assertTrue(text!!.contains("\"custom_schema\""), "Should use custom schema name")
    }

    @Test
    fun `should handle entity without Id annotation gracefully`() {
        val source = SourceFile.kotlin(
            "NoIdEntity.kt",
            """
            package com.example
            data class NoIdEntity(
                val name: String,
                val value: Int
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val file = readKspGeneratedBySimpleName(result, "QNoIdEntity")
        assertNull(file, "Should not generate Q-class for entity without @Id")
    }

    @Test
    fun `should generate metadata with correct SQL types`() {
        val source = SourceFile.kotlin(
            "TypedEntity.kt",
            """
            package com.example
            import org.springframework.data.annotation.Id

            data class TypedEntity(
                @Id val id: Long,
                val name: String,
                val count: Int
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QTypedEntity")
        assertNotNull(text)
        val t = text!!

        // Accept fully-qualified or simple 'Types' references
        assertTrue(t.contains("Types.BIGINT") || t.contains("java.sql.Types.BIGINT"), "Should use BIGINT for Long")
        assertTrue(t.contains("Types.VARCHAR") || t.contains("java.sql.Types.VARCHAR"), "Should use VARCHAR for String")
        assertTrue(t.contains("Types.INTEGER") || t.contains("java.sql.Types.INTEGER"), "Should use INTEGER for Int")
    }

    @Test
    fun `should generate correct package structure`() {
        val source = SourceFile.kotlin(
            "TestEntity.kt",
            """
            package com.example.sub.package
            import org.springframework.data.annotation.Id

            data class TestEntity(
                @Id val id: Long,
                val name: String
            )
            """.trimIndent()
        )

        val result = compileKsp(source)
        assertEquals(KotlinSymbolProcessing.ExitCode.OK, result)

        val text = readKspGeneratedBySimpleName(result, "QTestEntity")
        assertNotNull(text)
        assertTrue(text!!.trimStart().startsWith("package com.example.sub.package"), "Should preserve package structure")
    }

    // -------------------- helpers --------------------

    private fun compileKsp(vararg sourceFiles: SourceFile) : JvmCompilationResult {
        val result = KotlinCompilation().apply {
            sources = sourceFiles.asList()
            // KSP only:
            symbolProcessorProviders = listOf(SpringDataJdbcKspProcessorProvider()).toMutableList()

            inheritClassPath = true     // ensures Spring Data annotations on test classpath are found
            kspIncremental = false
            verbose = false

            // Make the toolchain consistent with your project (JDK 17 etc.)
            jvmTarget = "17"
            kotlincArguments = listOf(
                "-Xjsr305=strict",
                "-Xjvm-default=all",
                "-Xjdk-release=17"
            )

            // If your processor reads options, pass them here:
            // kspArgs = mapOf("infobip.querydsl.naming" to "snake_case")
        }.compile()

        return result
    }

    private fun readKspGeneratedBySimpleName(
        result: JvmCompilationResult,
        simpleName: String
    ): String? = readKspGenerated(result) { it.nameWithoutExtension == simpleName }

    private fun readKspGenerated(
        result: JvmCompilationResult,
        matcher: (File) -> Boolean
    ): String? {
        val root = result.outputDirectory.resolve("ksp").resolve("sources")
        val candidates = listOf(
            root.resolve("java"),
            root.resolve("kotlin")
        ).filter { it.exists() }

        val file = candidates
            .asSequence()
            .flatMap { it.walkTopDown().filter(File::isFile).asSequence() }
            .firstOrNull { f ->
                (f.extension == "java" || f.extension == "kt") && matcher(f)
            }

        return file?.readText()
    }
}
