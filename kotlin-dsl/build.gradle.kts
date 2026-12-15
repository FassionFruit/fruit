plugins {
    kotlin("jvm") version "2.4.10"
}

group = "io.github.fassionfruit"
version = rootProject.version

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

tasks.test {
    useJUnitPlatform()
}