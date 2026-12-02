import java.util.Properties

plugins {
    id("buildsrc.convention.java-jvm")
    `java-library`
    id("eu.kakde.gradle.sonatype-maven-central-publisher") version "1.1.0"
}

dependencies {
    api(project(":api"))

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    jvmArgs(
        "--enable-preview",
        "--enable-native-access=ALL-UNNAMED"
    )

    testLogging {
        showStandardStreams = true
        events("passed", "failed", "skipped")
    }

    dependsOn(buildNativeTestLibraries)
}
val nativeTestSources = fileTree("../native") {
    include("*.c")
}

val buildNativeTestLibraries = nativeTestSources.files.map { source ->
    tasks.register<Exec>("buildNativeTest${source.nameWithoutExtension.replaceFirstChar { it.uppercase() }}") {
        val output = source.resolveSibling("${source.nameWithoutExtension}.so")

        inputs.file(source)
        outputs.file(output)

        commandLine(
            "gcc",
            "-shared",
            "-fPIC",
            source,
            "-o",
            output.absolutePath
        )
    }
}

val publishProps = Properties()
val publishPropsFile = rootProject.file("publish.properties")

if (publishPropsFile.exists()) {
    publishPropsFile.inputStream().use(publishProps::load)
}

ext["signing.keyId"] = publishProps["signing.keyId"] ?: ""
ext["signing.password"] = publishProps["signing.password"] ?: ""
ext["signing.secretKeyRingFile"] = publishProps["signing.secretKeyRingFile"] ?: ""

val sonatypeUsername = publishProps["nexusUsername"] as? String ?: ""

val sonatypePassword = publishProps["nexusPassword"] as? String ?: ""

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }

    withSourcesJar()
    withJavadocJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.compilerArgs.add("--enable-preview")
}

object Meta {
    const val ARTIFACT_ID = "core"

    const val DESC = "FassionFruit Java FFM binding library"
    const val LICENSE = "Apache License, Version 2.0"
    const val LICENSE_URL = "https://www.apache.org/licenses/LICENSE-2.0.txt"

    const val GITHUB_REPO = "FassionFruit/fruit"
}

sonatypeCentralPublishExtension {
    groupId.set(rootProject.group.toString())
    artifactId.set(Meta.ARTIFACT_ID)
    version.set(rootProject.version.toString())

    componentType.set("java")
    publishingType.set("USER_MANAGED")

    shaAlgorithms.set(listOf("SHA-256", "SHA-512"))

    username.set(
        System.getenv("SONATYPE_USERNAME") ?: sonatypeUsername
    )

    password.set(
        System.getenv("SONATYPE_PASSWORD") ?: sonatypePassword
    )

    pom {
        name.set("FassionFruit Core")
        description.set(Meta.DESC)
        url.set("https://github.com/${Meta.GITHUB_REPO}")

        licenses {
            license {
                name.set(Meta.LICENSE)
                url.set(Meta.LICENSE_URL)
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
            url.set("https://github.com/${Meta.GITHUB_REPO}")
            connection.set(
                "scm:git:https://github.com/${Meta.GITHUB_REPO}.git"
            )
            developerConnection.set(
                "scm:git:ssh://github.com/${Meta.GITHUB_REPO}.git"
            )
        }

        issueManagement {
            system.set("GitHub")
            url.set(
                "https://github.com/${Meta.GITHUB_REPO}/issues"
            )
        }
    }
}
