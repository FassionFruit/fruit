# Examples

The examples project demonstrates the FassionFruit APIs and the native auto-binding Gradle workflow.

- `examples.basic`: primitive values and enums
- `examples.strings`: native strings
- `examples.pointers`: `MemorySegment` pointers
- `examples.structures`: native structures
- `examples.unions`: native unions
- `examples.callbacks`: Java callbacks called from Rust through the C ABI
- `examples.critical`: short critical downcalls

## Native auto-binding

The single `native/` Cargo project exports the C ABI used by both example APIs. `CExample` and `RustExample` are generated from the same library metadata, and the Gradle plugin reads that metadata directly from Rust source, so no `build.rs` is needed.

```java
System.out.println(RustExample.add(10, 20));
System.out.println(RustExample.multiply(6, 7));
System.out.println(RustExample.subtract(30, 12));
System.out.println(RustExample.get_version());
```

Build and test the generated bindings:

```bash
./gradlew :examples:compileJava
./gradlew :examples:test
./gradlew :examples:jar
```

`NativeAutoBindingTest` verifies both Rust libraries through their C ABI, including strings, structures, unions, and fixed-size arrays. The test task enables Java native access for the FFM linker. The JAR task packages native libraries under `META-INF/fassionfruit/native/<os>-<architecture>/` and metadata under `META-INF/fassionfruit/metadata/`.

For a direct run from compiled classes on Linux, use the generated native output directories:

```bash
java \
  --enable-native-access=ALL-UNNAMED \
  -Djava.library.path=build/fassionfruit/native/native/linux-x86_64 \
  -cp build/classes/java/main:build/resources/main \
  examples.rust.AutoBindingExample
```

The examples project is not included in Maven publications; only `core` and `kotlin-dsl` are published by the root build.

## Cross-platform native builds

To build and package the example libraries for multiple platforms, add the targets to the native build configuration in `examples/build.gradle.kts`:

```kotlin
import io.github.fassionfruit.gradle.NativeBuildSystem
import io.github.fassionfruit.gradle.Platforms

fassionfruit {
    native {
        sourceDirectory.set(layout.projectDirectory.dir("native"))

        build {
            system.set(NativeBuildSystem.CROSS)
            profile.set("Release")
            crossPlatform(
                Platforms.WINDOWS_X86_64,
                Platforms.WINDOWS_ARM64,
                Platforms.MACOS_X86_64,
                Platforms.MACOS_ARM64,
                Platforms.LINUX_X86_64,
                Platforms.LINUX_ARM64,
            )
        }
    }
}
```

The build runs once per selected target and packages the library under `META-INF/fassionfruit/native/<os>-<architecture>/`. Install Cross and a container engine to build selected Rust targets:

```bash
cargo install cross --locked
rustup target add x86_64-pc-windows-gnu aarch64-pc-windows-msvc \
  x86_64-apple-darwin aarch64-apple-darwin \
  x86_64-unknown-linux-gnu aarch64-unknown-linux-gnu
```

Cross supplies target linkers for supported targets. Apple targets require a custom Cross image containing a macOS SDK; Cross does not distribute Apple SDK images. Configure those images in `Cross.toml` before selecting the macOS targets.

Run the example packaging task with:

```bash
./gradlew :examples:jar
```
