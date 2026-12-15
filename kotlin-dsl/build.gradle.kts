plugins {
    kotlin("jvm") version "2.4.21"
    `java-library`
    id("eu.kakde.gradle.sonatype-maven-central-publisher") version "1.0.6"
}

group = rootProject.group
version = rootProject.version

dependencies {
    api(project(":core"))

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    jvmToolchain(25)
}

java {
    withSourcesJar()
    withJavadocJar()
}

tasks.test {
    useJUnitPlatform()
}

sonatypeCentralPublishExtension {
    groupId.set(rootProject.group.toString())
    artifactId.set("kotlin-dsl")
    version.set(rootProject.version.toString())

    componentType.set("java")
    publishingType.set("USER_MANAGED")
    shaAlgorithms.set(listOf("SHA-256", "SHA-512"))

    username.set(System.getenv("SONATYPE_USERNAME") ?: "")
    password.set(System.getenv("SONATYPE_PASSWORD") ?: "")

    pom {
        name.set("FassionFruit Kotlin DSL")
        description.set("Kotlin DSL for FassionFruit native bindings")
        url.set("https://github.com/FassionFruit/fruit")

        licenses {
            license {
                name.set("Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }

        developers {
            developer {
                id.set("fassionfruit")
                name.set("FassionFruit")
                url.set("https://github.com/FassionFruit")
            }
        }

        scm {
            url.set("https://github.com/FassionFruit/fruit")
            connection.set("scm:git:https://github.com/FassionFruit/fruit.git")
            developerConnection.set("scm:git:ssh://github.com/FassionFruit/fruit.git")
        }

        issueManagement {
            system.set("GitHub")
            url.set("https://github.com/FassionFruit/fruit/issues")
        }
    }
}
