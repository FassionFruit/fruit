package io.github.fassionfruit.gradle

import org.gradle.api.GradleException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.nio.file.Files

class NativeTargetTest {
    @Test
    fun mapsSupportedDslNamesToRustTriples() {
        assertEquals("x86_64-pc-windows-msvc", NativeTarget.fromDslName("windowsX64").rustTargetTriple)
        assertEquals("x86_64-unknown-linux-gnu", NativeTarget.fromDslName("linuxX64").rustTargetTriple)
        assertEquals("aarch64-apple-darwin", NativeTarget.fromDslName("macosArm64").rustTargetTriple)
    }

    @Test
    fun acceptsTargetsInsideBuildOptions() {
        val project = org.gradle.testfixtures.ProjectBuilder.builder().build()
        val options = project.objects.newInstance(NativeBuildOptions::class.java, project.objects)
        options.target("windowsX64", "linuxX64", "windowsX64")
        assertEquals(listOf(NativeTarget.WINDOWS_X64, NativeTarget.LINUX_X64), options.targets.get())
    }

    @Test
    fun rejectsUnknownDslNames() {
        assertThrows(GradleException::class.java) { NativeTarget.fromDslName("freebsdX64") }
    }

    @Test
    fun deduplicatesTargetsConfiguredByNativeExtension() {
        val project = org.gradle.testfixtures.ProjectBuilder.builder().build()
        val extension = project.objects.newInstance(NativeExtension::class.java, project.objects, project)
        extension.target("windowsX64", "linuxX64", "windowsX64")
        assertEquals(listOf(NativeTarget.WINDOWS_X64, NativeTarget.LINUX_X64), extension.targets.get())
    }
    @Test
    fun packagesEachConfiguredPlatformDirectory() {
        val project = org.gradle.testfixtures.ProjectBuilder.builder().build()
        val input = Files.createTempDirectory("native-target-input").toFile()
        val output = Files.createTempDirectory("native-target-output").toFile()
        try {
            val linux = input.resolve("native/linux-x86_64/libfruit.so")
            val windows = input.resolve("native/windows-x86_64/fruit.dll")
            linux.parentFile.mkdirs(); linux.writeBytes(byteArrayOf(1))
            windows.parentFile.mkdirs(); windows.writeBytes(byteArrayOf(2))
            val task = project.tasks.create("packageNative", PackageNativeTask::class.java)
            task.inputDirectory.set(input)
            task.outputDirectory.set(output)
            task.targetTriple.set("")
            task.targetOs.set("Linux")
            task.targetArchitecture.set("amd64")
            task.nativeTargets.set(listOf(NativeTarget.LINUX_X64, NativeTarget.WINDOWS_X64))

            task.packageNativeLibraries()

            assertEquals(true, output.resolve("native/linux-x86_64/libfruit.so").isFile)
            assertEquals(true, output.resolve("native/windows-x86_64/fruit.dll").isFile)
        } finally {
            input.deleteRecursively(); output.deleteRecursively()
        }
    }
}
