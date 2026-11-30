import io.github.fassionfruit.gradle.NativeBuildSystem

plugins {
    id("java")
    id("io.github.fassionfruit")
}

group = "io.github.fassionfruit"
version = rootProject.version

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":core"))

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

val configuredNativeTargets = providers.gradleProperty("fassionfruit.targets")
    .orNull
    ?.split(",")
    ?.map(String::trim)
    ?.filter(String::isNotEmpty)
    .orEmpty()

val configuredCmakeToolchains = listOf(
    "windowsX64", "windowsArm64", "linuxX64", "linuxArm64", "macosX64", "macosArm64"
).mapNotNull { targetName ->
    val variableName = "FASSIONFRUIT_CMAKE_TOOLCHAIN_${targetName.replace(Regex("([a-z])([A-Z])"), "$1_$2").uppercase()}"
    System.getenv(variableName)?.let { targetName to it }
}.toMap()

fassionfruit {
    native {
        if (configuredNativeTargets.isNotEmpty()) {
            target(*configuredNativeTargets.toTypedArray())
        }

        sourceDirectory.set(layout.projectDirectory.dir("native"))
        additionalSourceDirectories.from(layout.projectDirectory.dir("native-rust"))

        build {
            system.set(NativeBuildSystem.AUTO)
            profile.set("Release")
            toolchainFiles.set(configuredCmakeToolchains)
        }
    }
}
