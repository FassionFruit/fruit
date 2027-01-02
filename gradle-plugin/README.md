# FassionFruit Gradle Plugin

A Gradle plugin for simplifying native library development and integration in Java and Kotlin projects using [FassionFruit](https://github.com/FassionFruit/fruit).

It automates native library builds and packages the resulting binaries into your application JAR, making native library integration easier without manually configuring every build step.

## Features

- **Automated Native Builds** - Build native libraries as part of your Gradle build.
- **Multiple Build Systems** - Supports CMake, Cargo, Make, and custom commands.
- **Custom Build Commands** - Use your own scripts and build tools.
- **Automatic Packaging** - Packages native binaries into your application JAR.
- **Configurable Build Profiles** - Configure build profiles such as Debug and Release.
- **Gradle Task Integration** - Native builds are integrated into the Gradle task lifecycle.

## Requirements

- Gradle 9.0 or later
- JDK 25 or later
- A supported native build tool (depending on your project)

## Cross-compilation requirements

When building native libraries for multiple platforms, install the Rust targets and toolchains required by each target. The following instructions apply to Cargo/Rust projects.

### Linux host: Linux and Windows x64

To build both Linux `.so` and Windows `.dll` files on Linux, install MinGW-w64 and the Windows GNU Rust target.

Arch Linux:

```bash
sudo pacman -S mingw-w64-gcc
rustup target add x86_64-pc-windows-gnu
```

Ubuntu / Debian:

```bash
sudo apt install gcc-mingw-w64-x86-64
rustup target add x86_64-pc-windows-gnu
```

The plugin automatically configures `x86_64-w64-mingw32-gcc` as the Cargo linker on Linux for `WINDOWS_X86_64` when no linker override is provided. If the project uses additional native dependencies, their Windows-compatible toolchains and libraries may also be required.

```kotlin
import io.github.fassionfruit.gradle.Platforms

fassionfruit {
    native {
        build {
            crossPlatform(
                Platforms.LINUX_X86_64,
                Platforms.WINDOWS_X86_64
            )
        }
    }
}
```

Run `./gradlew build` to build and package both targets. The resulting JAR contains binaries under `native/linux-x86_64/` and `native/windows-x86_64/` within `META-INF/fassionfruit/`.

### Windows host

Install Rust and Cargo with the toolchain matching your target. For the Windows x64 GNU target, install a compatible MinGW-w64 toolchain and add its `bin` directory to `PATH`, then run:

```powershell
rustup target add x86_64-pc-windows-gnu
```

For Linux targets from Windows, use WSL with the Linux toolchain or configure a suitable cross-compilation toolchain. Installing a Rust target alone does not provide the required linker or system libraries.

## Installation

Apply the plugin in your `build.gradle.kts`:

```kotlin
plugins {
    java
    id("io.github.fassionfruit") version "version"
}
```

## Project Structure

The plugin uses the `native/` directory as the default native source directory.

```text
your-project/
├── native/
│   ├── CMakeLists.txt
│   ├── Cargo.toml
│   └── src/
│       └── lib.rs
├── src/
│   └── main/
│       ├── java/
│       └── fruit/
│           └── NativeLibraries.native
├── build.gradle.kts
└── settings.gradle.kts
```

You can customize the source and output directories through the plugin configuration.

## Configuration

### Basic Configuration

```kotlin
import io.github.fassionfruit.gradle.NativeBuildSystem

plugins {
    java
    id("io.github.fassionfruit") version "0.6.1"
}

fassionfruit {
    native {
        sourceDirectory.set(
            layout.projectDirectory.dir("native")
        )

        build {
            system.set(NativeBuildSystem.AUTO)
            profile.set("Release")
        }
    }
}
```

### Build Systems

The plugin supports the following build systems:

| Build System | Description |
|---|---|
| `AUTO` | Automatically detects the build system |
| `CMAKE` | Uses CMake |
| `CARGO` | Uses Cargo |
| `CROSS` | Uses the `cross` Cargo subcommand and a container engine for target cross-compilation |
| `MAKE` | Uses Make |
| `CUSTOM` | Executes a custom command |

When using `AUTO`, the plugin detects the build system based on files in the native source directory:

- `CMakeLists.txt` → CMake
- `Cargo.toml` → Cargo
- `Makefile` → Make

### Custom Build Commands

You can use your own build scripts instead of the built-in build systems.

```kotlin
fassionfruit {
    native {
        build {
            system.set(NativeBuildSystem.CUSTOM)

            command.set("./build-native.sh")
            arguments.set(listOf("--release"))
        }
    }
}
```

The custom command receives the following environment variables:

| Variable | Description |
|---|---|
| `FASSIONFRUIT_OUTPUT_DIR` | Directory where native binaries should be placed |
| `FASSIONFRUIT_PROFILE` | Selected build profile |

Example `build-native.sh`:

```bash
#!/usr/bin/env bash
set -e

mkdir -p "$FASSIONFRUIT_OUTPUT_DIR"

cargo build --release

cp target/release/libexample.so \
   "$FASSIONFRUIT_OUTPUT_DIR/"
```

Make sure your custom build command places the resulting shared libraries in `FASSIONFRUIT_OUTPUT_DIR`.


## Native auto-binding

An empty Java class annotated with `@NativeLibrary` is replaced at compile time by a generated class exposing public static methods. The generated methods delegate to the existing FFM interface loader, so the runtime still uses Java FFM and does not use JNI.

```java
package example;

import io.github.fassionfruit.annotation.NativeLibrary;

@NativeLibrary("native_example_rust")
public final class RustExample {
}
```

After applying the plugin, the generated API can be called directly from Java or Kotlin:

```java
int result = RustExample.add(10, 20);
```

The default `native/` directory is built automatically. Additional native projects can be registered without replacing the default directory:

```kotlin
fassionfruit {
    native {
        additionalSourceDirectories.from(layout.projectDirectory.dir("native-rust"))
    }
}
```

### Metadata generation

- Rust projects are built directly by the Gradle plugin with Cargo. The plugin extracts `extern "C"` functions exported with `#[no_mangle]`, `#[unsafe(no_mangle)]`, or `#[export_name = "..."]` and `#[repr(C)]` structures from Rust source and writes language-independent `*.ffm.json` metadata. No crate `build.rs` or custom metadata generator is required.
- C and C++ projects use Clang's JSON AST (`clang -Xclang -ast-dump=json`). The plugin associates source files listed in CMake `add_library(...)` declarations with their library targets. C++ functions must have C linkage (`extern "C"`) so the exported symbol is unambiguous.
- The metadata records the library, C ABI/calling convention, target and pointer width, exported symbol, Java-facing method name, return type, parameter names/types, and source-derived structure/union fields and fixed array lengths. Function signatures are read from source ASTs, never guessed from binary symbols.

Auto-generated methods currently support `void`, 8/16/32/64-bit integers, pointer-sized Rust integers on the supported 64-bit targets, `float`, `double`, C strings, raw pointers, C-compatible structures/unions, and one-dimensional fixed-size structure arrays. Structure and union interfaces are generated from source metadata and can be allocated with `FFM.allocateStructure(...)`. Platform-dependent C `long`, callbacks, bitfields, custom alignment, and by-value aggregate function parameters are rejected rather than assigned an incorrect ABI. Use `FFM.load(...)` with `@NativeSymbol` and the existing structure annotations for unsupported signatures.

Binding declarations in `src/main/fruit/*.native` support both `NativeLibrary(name = "ClassName", path = "native_library", package = "example.package")` and the shorthand `ClassName(path = "native_library", package = "example.package")`. One file may contain multiple declarations. The parser and Java generator are independent components. Kotlin source can call the generated Java static API. Clang must be available on `PATH` for C/C++ metadata extraction. Configure a custom executable or extra include/define arguments when needed:

```kotlin
fassionfruit {
    native {
        build {
            clangCommand.set("clang")
            clangArguments.set(listOf("-Inative/include", "-DMY_FEATURE=1"))
        }
    }
}
```

Rust metadata generation requires Cargo only. The Gradle plugin performs metadata extraction, so a crate does not need a `build.rs` for FassionFruit.

The generation task is `fassionfruitGenerateBindings`; it runs as part of Java compilation. Native binaries are packaged under `META-INF/fassionfruit/native/<os>-<architecture>/` and extracted by the FassionFruit runtime when loaded from a JAR. Source-derived metadata is packaged under `META-INF/fassionfruit/metadata/`.

## Build Tasks

The plugin registers the following Gradle tasks:

| Task | Description |
|---|---|
| `fassionfruitNativeBuild` | Builds native libraries |
| `fassionfruitPackageNative` | Packages native binaries and metadata |
| `fassionfruitGenerateBindings` | Generates Java static binding classes from metadata |

The native packaging task is integrated with the Java `processResources` task.

You can build and package everything with:

```bash
./gradlew build
```

## JAR Packaging

Native libraries are packaged under:

```text
META-INF/fassionfruit/
```

The resulting JAR contains platform-specific native binaries and source-derived metadata.

Example:

```text
your-application.jar
└── META-INF/
    └── fassionfruit/
        ├── metadata/
        │   ├── native_example.ffm.json
        │   └── native_example_rust.ffm.json
        └── native/
            └── linux-x86_64/
                ├── libnative_example.so
                └── libnative_example_rust.so
```

## Supported Native Libraries

The plugin currently recognizes the following shared library extensions:

- Windows: `.dll`
- Linux: `.so`, `.so.*`
- macOS: `.dylib`

Static libraries are not packaged as runtime native libraries.

## License

This project is licensed under the [Apache License 2.0](../LICENSE).
