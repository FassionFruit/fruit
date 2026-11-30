package io.github.fassionfruit.gradle

import org.gradle.api.GradleException

enum class NativeTarget(val rustTargetTriple: String, val os: String, val architecture: String, val cmakeSystemName: String, val cmakeProcessor: String) {
    WINDOWS_X64("x86_64-pc-windows-msvc", "windows", "x86_64", "Windows", "AMD64"),
    WINDOWS_ARM64("aarch64-pc-windows-msvc", "windows", "aarch64", "Windows", "ARM64"),
    LINUX_X64("x86_64-unknown-linux-gnu", "linux", "x86_64", "Linux", "x86_64"),
    LINUX_ARM64("aarch64-unknown-linux-gnu", "linux", "aarch64", "Linux", "aarch64"),
    MACOS_X64("x86_64-apple-darwin", "macos", "x86_64", "Darwin", "x86_64"),
    MACOS_ARM64("aarch64-apple-darwin", "macos", "aarch64", "Darwin", "arm64");

    val dslName: String get() = name.lowercase().split('_').let { (os, arch) -> os + arch.replaceFirstChar { it.uppercase() } }

    companion object {
        fun fromDslName(name: String): NativeTarget = entries.firstOrNull { it.dslName.equals(name.trim(), true) }
            ?: throw GradleException("Unsupported FassionFruit native target '$name'. Supported targets: ${entries.joinToString { it.dslName }}")
    }
}
