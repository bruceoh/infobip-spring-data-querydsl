# KSP Migration Guide

This guide will help you migrate from KAPT to KSP for Querydsl Q-class generation with Infobip Spring Data Querydsl.

## Background

KAPT (Kotlin Annotation Processing Tool) is in maintenance mode, and the Kotlin team recommends migrating to KSP (Kotlin Symbol Processing) for better build performance and improved developer experience.

## Prerequisites

- Kotlin 1.9.0 or higher (Kotlin 2.x recommended for best KSP support)
- Gradle 7.0 or higher (for Gradle projects)
- Maven 3.8 or higher (for Maven projects)

## Migration Steps

### For Gradle Projects (Kotlin DSL)

**1. Remove KAPT plugin and dependencies:**

Remove from `build.gradle.kts`:
```kotlin
plugins {
    kotlin("kapt") version "2.2.10"  // Remove this
}

dependencies {
    kapt("com.infobip:infobip-spring-data-jdbc-annotation-processor:10.0.0-SNAPSHOT")  // Remove
    kapt("io.github.openfeign.querydsl:querydsl-apt:7.0:jpa")  // Remove if using JPA
}
```

**2. Add KSP plugin and dependencies:**

Add to `build.gradle.kts`:
```kotlin
plugins {
    // Use KSP version matching your Kotlin version
    // For Kotlin 2.2.10, use:
    id("com.google.devtools.ksp") version "2.2.10-2.0.2"

    // For Kotlin 1.9.0, use:
    // id("com.google.devtools.ksp") version "1.9.0-1.0.13"
}

dependencies {
    implementation("com.infobip:infobip-spring-data-r2dbc-querydsl-boot-starter:10.0.0-SNAPSHOT")

    // For JDBC/R2DBC entities with Spring Data annotations
    ksp("com.infobip:infobip-spring-data-jdbc-ksp-annotation-processor:10.0.0-SNAPSHOT")

    // For JPA entities (if needed)
    ksp("io.github.openfeign.querydsl:querydsl-ksp-codegen:7.0")
}

// Configure source sets to include KSP generated code
kotlin {
    sourceSets.main {
        kotlin.srcDir("build/generated/ksp/main/kotlin")
    }
    sourceSets.test {
        kotlin.srcDir("build/generated/ksp/test/kotlin")
    }
}
```

**3. Update your IDE:**

For IntelliJ IDEA, you need to mark the generated sources as source roots:
- Right-click on `build/generated/ksp/main/kotlin`
- Select "Mark Directory as" → "Generated Sources Root"

### For Maven Projects

**1. Remove KAPT configuration:**

Remove from `pom.xml`:
```xml
<plugin>
    <groupId>org.jetbrains.kotlin</groupId>
    <artifactId>kotlin-maven-plugin</artifactId>
    <configuration>
        <plugins>
            <plugin>kapt</plugin>  <!-- Remove -->
        </plugins>
    </configuration>
</plugin>

<dependency>
    <groupId>com.infobip</groupId>
    <artifactId>infobip-spring-data-jdbc-annotation-processor</artifactId>
    <version>10.0.0-SNAPSHOT</version>
    <scope>provided</scope>  <!-- Remove -->
</dependency>
```

**2. Add KSP configuration:**

Currently, KSP has limited Maven support. We recommend using Gradle for the best KSP experience.

If you must use Maven, you can use the `kotlin-maven-symbol-processing` plugin (experimental):

```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.jetbrains.kotlin</groupId>
            <artifactId>kotlin-maven-plugin</artifactId>
            <version>2.2.10</version>
            <executions>
                <execution>
                    <id>compile</id>
                    <goals>
                        <goal>compile</goal>
                    </goals>
                    <configuration>
                        <sourceDirs>
                            <sourceDir>${project.basedir}/src/main/kotlin</sourceDir>
                            <sourceDir>${project.build.directory}/generated-sources/ksp</sourceDir>
                        </sourceDirs>
                    </configuration>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>

<dependencies>
    <dependency>
        <groupId>com.infobip</groupId>
        <artifactId>infobip-spring-data-jdbc-ksp-annotation-processor</artifactId>
        <version>10.0.0-SNAPSHOT</version>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

### Verification

After migration, rebuild your project:

**Gradle:**
```bash
./gradlew clean build
```

**Maven:**
```bash
mvn clean install
```

Verify that Q-classes are generated in:
- Gradle: `build/generated/ksp/main/kotlin` or `build/generated/ksp/main/java`
- Maven: `target/generated-sources/ksp`

## Expected Performance Improvements

After migrating to KSP, you should see:
- **Faster builds**: KSP is up to 2x faster than KAPT
- **Better IDE experience**: Faster indexing and code completion
- **Lower memory usage**: KSP uses less memory than KAPT

## Differences Between KAPT and KSP

### Generated Code Location

- **KAPT**: `build/generated/source/kapt/`
- **KSP**: `build/generated/ksp/`

### Incremental Compilation

KSP has better incremental compilation support, meaning only affected files are reprocessed when you make changes.

## Troubleshooting

### Q-classes not found

If your IDE cannot find the generated Q-classes:

1. **Gradle**: Run `./gradlew kspKotlin` to trigger KSP processing
2. **IntelliJ IDEA**: File → Invalidate Caches → Invalidate and Restart
3. Verify the generated sources are marked as source roots

### KSP version compatibility

**Important**: Your KSP plugin version must match your project's Kotlin version.

The KSP version format is `{Kotlin version}-{KSP release}`.

Examples:
- Kotlin 1.9.0 → KSP 1.9.0-1.0.13
- Kotlin 2.0.x → KSP 2.0.x-1.0.x
- Kotlin 2.2.10 → KSP 2.2.10-2.0.2

The `infobip-spring-data-jdbc-ksp-annotation-processor` library is compiled with Kotlin 2.1.0 internally, but works with any Kotlin version ≥ 1.9.0 in your project. Since it's a build-time dependency (annotation processor), version compatibility is not an issue.

## Example Project Structure

```
my-project/
├── build.gradle.kts
├── src/
│   ├── main/
│   │   └── kotlin/
│   │       └── com/example/
│   │           └── Person.kt
│   └── test/
│       └── kotlin/
│           └── com/example/
│               └── PersonRepositoryTest.kt
└── build/
    └── generated/
        └── ksp/
            └── main/
                └── java/
                    └── com/example/
                        └── QPerson.java
```

## Additional Resources

- [KSP Documentation](https://kotlinlang.org/docs/ksp-overview.html)
- [KSP Quickstart](https://kotlinlang.org/docs/ksp-quickstart.html)
- [OpenFeign Querydsl](https://github.com/OpenFeign/querydsl)
- [Infobip Spring Data Querydsl README](README.md)

## Support

For issues or questions:
- [GitHub Issues](https://github.com/infobip/infobip-spring-data-querydsl/issues)
