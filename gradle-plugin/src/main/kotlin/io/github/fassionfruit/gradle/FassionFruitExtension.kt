
package io.github.fassionfruit.gradle

import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import javax.inject.Inject

open class FassionFruitExtension @Inject constructor(
    objects: ObjectFactory,
    project: Project
) {
    val native = objects.newInstance(
        NativeExtension::class.java,
        objects,
        project
    )

    val bindingSourceDirectory: DirectoryProperty =
        objects.directoryProperty()
            .convention(
                project.layout.projectDirectory.dir("src/main/fruit")
            )

    fun native(action: Action<NativeExtension>) {
        action.execute(native)
    }
}

open class NativeExtension @Inject constructor(
    objects: ObjectFactory,
    project: Project
) {
    val sourceDirectory: DirectoryProperty =
        objects.directoryProperty()
            .convention(
                project.layout.projectDirectory.dir("native")
            )

    val additionalSourceDirectories = objects.fileCollection()

    val outputDirectory: DirectoryProperty =
        objects.directoryProperty()
            .convention(
                project.layout.buildDirectory.dir("fassionfruit/native")
            )

    val buildDirectory: DirectoryProperty =
        objects.directoryProperty()
            .convention(
                project.layout.buildDirectory.dir("fassionfruit/native-build")
            )

    val targets: ListProperty<NativeTarget> = objects.listProperty(NativeTarget::class.java).convention(emptyList())

    /** Select one or more cross-compilation targets by DSL name, such as windowsX64. */
    fun target(vararg names: String) {
        targets.set(names.map(NativeTarget::fromDslName).distinct())
    }

    val build = objects.newInstance(
        NativeBuildOptions::class.java,
        objects
    )

    val packaging = objects.newInstance(
        NativePackagingOptions::class.java,
        objects
    )

    fun build(action: Action<NativeBuildOptions>) {
        action.execute(build)
    }

    fun packaging(action: Action<NativePackagingOptions>) {
        action.execute(packaging)
    }
}

open class NativeBuildOptions @Inject constructor(
    objects: ObjectFactory
) {
    val system: Property<NativeBuildSystem> =
        objects.property(NativeBuildSystem::class.java)
            .convention(NativeBuildSystem.AUTO)

    val profile: Property<String> =
        objects.property(String::class.java)
            .convention("Release")

    val command: Property<String> =
        objects.property(String::class.java)
            .convention("")

    val arguments: ListProperty<String> =
        objects.listProperty(String::class.java)
            .convention(emptyList())

    val clangArguments: ListProperty<String> =
        objects.listProperty(String::class.java)
            .convention(emptyList())

    val clangCommand: Property<String> =
        objects.property(String::class.java)
            .convention("clang")

    val environment: MapProperty<String, String> =
        objects.mapProperty(
            String::class.java,
            String::class.java
        ).convention(emptyMap())

    val target: Property<String> =
        objects.property(String::class.java)
            .convention("")

    /** Targets to build and package, selected by DSL names such as windowsX64. */
    val targets: ListProperty<NativeTarget> = objects.listProperty(NativeTarget::class.java).convention(emptyList())

    fun target(vararg names: String) {
        targets.set(names.map(NativeTarget::fromDslName).distinct())
    }

    /** Optional CMake toolchain files keyed by target DSL name (for example, windowsX64). */
    val toolchainFiles: MapProperty<String, String> = objects.mapProperty(String::class.java, String::class.java).convention(emptyMap())
}

open class NativePackagingOptions @Inject constructor(
    objects: ObjectFactory
) {
    val os: Property<String> =
        objects.property(String::class.java)
            .convention(System.getProperty("os.name"))

    val architecture: Property<String> =
        objects.property(String::class.java)
            .convention(System.getProperty("os.arch"))
}
