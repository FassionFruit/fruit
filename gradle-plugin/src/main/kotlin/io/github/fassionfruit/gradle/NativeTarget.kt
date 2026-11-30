package io.github.fassionfruit.gradle

/** Supported native cross-compilation targets. */
enum class Platforms(
    val rustTargetTriple: String,
    val os: String,
    val architecture: String,
    val cmakeSystemName: String,
    val cmakeProcessor: String
) {
    WINDOWS_X86_64("x86_64-pc-windows-gnu", "windows", "x86_64", "Windows", "AMD64"),
    WINDOWS_ARM64("aarch64-pc-windows-msvc", "windows", "aarch64", "Windows", "ARM64"),
    LINUX_X86_64("x86_64-unknown-linux-gnu", "linux", "x86_64", "Linux", "x86_64"),
    LINUX_ARM64("aarch64-unknown-linux-gnu", "linux", "aarch64", "Linux", "aarch64"),
    MACOS_X86_64("x86_64-apple-darwin", "macos", "x86_64", "Darwin", "x86_64"),
    MACOS_ARM64("aarch64-apple-darwin", "macos", "aarch64", "Darwin", "arm64");

    val dslName: String get() {
        val osName = if (os == "macos") "macos" else os
        val architectureName = if (architecture == "x86_64") "X64" else "Arm64"
        return osName + architectureName
    }

    companion object {
        /** Compatibility spelling for the common x86_64 typo. */
        val WINDOWS_X84_64: Platforms get() = WINDOWS_X86_64
        val WINDOWS_ARM: Platforms get() = WINDOWS_ARM64
        val MAC_X86_64: Platforms get() = MACOS_X86_64
        val MAC_ARM64: Platforms get() = MACOS_ARM64
    }
}
