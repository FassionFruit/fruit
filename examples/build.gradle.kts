import io.github.fassionfruit.gradle.NativeBuildSystem
import io.github.fassionfruit.gradle.Platforms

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

fassionfruit {
    native {
        sourceDirectory.set(layout.projectDirectory.dir("native"))

        build {
            system.set(NativeBuildSystem.CARGO)
            profile.set("Release")

            crossPlatform(
                Platforms.LINUX_X86_64,
                Platforms.WINDOWS_X86_64
            )
        }
    }
}
