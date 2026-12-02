import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
    `java-gradle-plugin`
    id("com.gradle.plugin-publish") version "2.2.1"
    id("org.jetbrains.gradle.plugin.idea-ext") version "1.4.1"
}


group = "io.github.fassionfruit"
version = "0.5.4"

repositories {
    mavenCentral()
    gradlePluginPortal()
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    implementation(
        "org.jetbrains.gradle.plugin.idea-ext:org.jetbrains.gradle.plugin.idea-ext.gradle.plugin:1.4.1"
    )
}

gradlePlugin {
    website = "https://github.com/FassionFruit/fruit"
    vcsUrl = "https://github.com/FassionFruit/fruit"

    plugins {
        create("fassionFruit") {
            id = "io.github.fassionfruit"
            implementationClass = "io.github.fassionfruit.gradle.FassionFruitPlugin"

            displayName = "FassionFruit Gradle Plugin"
            description = """
                Gradle plugin for building and packaging native libraries
                with FassionFruit.
            """.trimIndent()

            tags = listOf(
                "native",
                "java-ffm",
                "kotlin",
                "native-build"
            )
        }
    }
}

tasks.test {
    useJUnitPlatform()
}

java.toolchain {
    languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}
