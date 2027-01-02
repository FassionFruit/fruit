package io.github.fassionfruit.gradle

import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Runs the plugin against a real CMake project; requires CMake, a C compiler, and Clang. */
class FassionFruitPluginFunctionalTest {
    @TempDir
    lateinit var project: File

    private fun write(path: String, text: String) =
        project.resolve(path).apply { parentFile.mkdirs() }.writeText(text.trimIndent())

    @Test
    fun generatesBindingsForCProjects() {
        write("settings.gradle.kts", "rootProject.name = \"sample\"")
        write("build.gradle.kts", "plugins { java; id(\"io.github.fassionfruit\") }")
        write("src/main/fruit/Libraries.native", "Sample(path = \"sample-c\", package = \"demo\")")
        write(
            "native/CMakeLists.txt",
            """
            cmake_minimum_required(VERSION 3.10)
            project(sample C)
            # add_library(disabled SHARED sample.c)
            add_library(sample-c SHARED sample.c)
            """
        )
        write(
            "native/sample.c",
            """
            #include <stddef.h>
            #include <stdint.h>
            typedef struct { int32_t id; size_t length; uint8_t bytes[4]; } Record;
            int32_t add(int32_t left, int32_t right) { return left + right; }
            size_t record_length(const Record* record, int64_t extra) { return record->length + extra; }
            int (*pick(void))(int) { return 0; }
            """
        )

        GradleRunner.create()
            .withProjectDir(project)
            .withPluginClasspath()
            .withArguments("fassionfruitGenerateBindings", "--stacktrace")
            .build()

        val generated = project.resolve("build/generated/sources/fassionfruit/main/java/demo/Sample.java").readText()
        assertTrue("public static int add(int left, int right)" in generated, generated)
        assertTrue("public static long record_length(Record record_, long extra)" in generated, generated)
        assertTrue("NativeArray<Byte> getBytes()" in generated, generated)
        assertFalse("pick" in generated, generated)
    }
}
