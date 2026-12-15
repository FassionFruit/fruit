
package io.github.fassionfruit.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.plugins.ide.idea.model.IdeaModel
import org.jetbrains.gradle.ext.IdeaExtPlugin
import org.jetbrains.gradle.ext.ProjectSettings
import org.jetbrains.gradle.ext.TaskTriggersConfig

class FassionFruitPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        val extension = project.extensions.create(
            "fassionfruit",
            FassionFruitExtension::class.java,
            project.objects,
            project
        )

        val generatedBindingsDirectory =
            project.layout.buildDirectory.dir(
                "generated/sources/fassionfruit/main/java"
            )
        
        val nativeSourceFiles = project.files(
            project.fileTree(extension.native.sourceDirectory) {
                exclude("**/.gradle/**", "**/build/**", "**/.git/**")
            },
            extension.native.additionalSourceDirectories.asFileTree.matching {
                exclude("**/.gradle/**", "**/build/**", "**/.git/**")
            }
        )

        val nativeBuild = project.tasks.register(
            "fassionfruitNativeBuild",
            NativeBuildTask::class.java
        ) {
            group = "fassionfruit"
            description = "Builds native libraries"

            sourceDirectory.set(extension.native.sourceDirectory)
            sourceFiles.from(nativeSourceFiles)
            additionalSourceDirectories.from(extension.native.additionalSourceDirectories)

            outputDirectory.set(extension.native.outputDirectory)
            buildDirectory.set(extension.native.buildDirectory)

            buildSystem.set(extension.native.build.system)
            profile.set(extension.native.build.profile)
            command.set(extension.native.build.command)
            arguments.set(extension.native.build.arguments)
            clangArguments.set(extension.native.build.clangArguments)
            clangCommand.set(extension.native.build.clangCommand)
            environment.set(extension.native.build.environment)
            target.set(extension.native.build.target)
            nativeTargets.set(extension.native.build.crossPlatforms)
            cmakeToolchainFiles.set(extension.native.build.toolchainFiles)
            cmakeToolchainInputs.from(
                extension.native.build.toolchainFiles.map { files ->
                    files.values.map { project.file(it) }
                }
            )

            onlyIf("Native project is not empty") {
                !nativeSourceFiles.isEmpty
            }
        }

        val packageNative = project.tasks.register(
            "fassionfruitPackageNative",
            PackageNativeTask::class.java
        ) {
            group = "fassionfruit"
            description = "Packages native libraries"

            dependsOn(nativeBuild)

            inputDirectory.set(extension.native.outputDirectory)
            targetTriple.set(extension.native.build.target)
            nativeTargets.set(extension.native.build.crossPlatforms)
            targetOs.set(extension.native.packaging.os)
            targetArchitecture.set(extension.native.packaging.architecture)

            outputDirectory.set(
                project.layout.buildDirectory.dir(
                    "generated/fassionfruit/native-resources"
                )
            )

            onlyIf("Native project is not empty") {
                !nativeSourceFiles.isEmpty
            }
        }

        val generateBindings = project.tasks.register(
            "fassionfruitGenerateBindings",
            GenerateNativeBindingsTask::class.java
        ) {
            group = "fassionfruit"
            description = "Generates Java bindings from .native declarations and native metadata"

            dependsOn(nativeBuild)

            sourceFiles.from(project.fileTree(extension.bindingSourceDirectory) { include("**/*.native") })
            metadataFiles.from(extension.native.outputDirectory)
            outputDirectory.set(generatedBindingsDirectory)
        }

        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            project.tasks.matching {
                it.name == "compileKotlin"
            }.configureEach {
                dependsOn(generateBindings)
            }
        }

        project.plugins.withId("java") {
            val sourceSets = project.extensions.getByType(
                SourceSetContainer::class.java
            )

            val generatedSources = generateBindings.flatMap {
                it.outputDirectory
            }

            sourceSets.named("main") {
                java.srcDir(generatedSources)
            }

            project.tasks.named(
                "compileJava",
                JavaCompile::class.java
            ).configure {
                dependsOn(generateBindings)
            }

            project.tasks.named(
                "compileTestJava",
                JavaCompile::class.java
            ).configure {
                dependsOn(generateBindings)
            }

            project.tasks.matching {
                it.name == "sourcesJar"
            }.configureEach {
                dependsOn(generateBindings)
            }

            project.tasks.named(
                "processResources",
                ProcessResources::class.java
            ).configure {
                dependsOn(packageNative)

                from(packageNative.flatMap { it.outputDirectory }) {
                    into("META-INF/fassionfruit")
                }
            }
        }

        val rootProject = project.rootProject

        rootProject.plugins.withType(IdeaExtPlugin::class.java) {
            val ideaModel = rootProject.extensions.findByType(IdeaModel::class.java)
                ?: return@withType

            val projectSettings = (ideaModel.project as ExtensionAware)
                .extensions.findByName("settings") as? ProjectSettings
                ?: return@withType

            val taskTriggers = (projectSettings as ExtensionAware)
                .extensions.findByName("taskTriggers") as? TaskTriggersConfig
                ?: return@withType

            taskTriggers.afterSync(generateBindings.get())
        }
    }
}
