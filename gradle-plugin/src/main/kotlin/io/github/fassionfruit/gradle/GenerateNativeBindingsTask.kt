package io.github.fassionfruit.gradle

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

abstract class GenerateNativeBindingsTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceFiles: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val metadataFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        output.mkdirs()

        val declarations = sourceFiles.asFileTree.files
            .filter { it.isFile && it.extension == "native" }
            .sortedBy { it.absolutePath }
            .flatMap(NativeDslParser::parse)

        val metadataEntries = metadataFiles.asFileTree.files
            .filter { it.isFile && it.extension.equals("json", true) }
            .sortedBy { it.absolutePath }
            .flatMap(::readMetadata)
        val metadataGroups = metadataEntries.groupBy { it.library }
        metadataGroups.forEach { (library, entries) ->
            val schemas = entries.map { metadata ->
                metadata.functions to metadata.structures
            }.distinct()
            if (schemas.size > 1) {
                throw GradleException(
                    "Conflicting native metadata for library '$library'. " +
                        "Its function or structure declarations differ between target platforms."
                )
            }
        }
        val metadata = metadataGroups.mapValues { (_, entries) -> entries.first() }

        if (metadata.isEmpty() && declarations.isEmpty()) {
            logger.lifecycle("FassionFruit: no native binding declarations found")
            return
        }

        var generated = 0
        val generator = JavaBindingGenerator(logger)
        val outputNames = mutableSetOf<String>()
        declarations.forEach { declaration ->
            if (!outputNames.add(declaration.qualifiedName)) {
                throw GradleException("Duplicate native binding declaration '${declaration.qualifiedName}'")
            }
            val library = metadata[declaration.path]
                ?: throw GradleException(
                    "No native metadata for '${declaration.path}' used by ${declaration.qualifiedName}. " +
                        "Make sure the native build generates FassionFruit metadata."
                )

            val javaFile = output.resolve(
                declaration.qualifiedName.replace('.', '/') + ".java"
            )
            javaFile.parentFile.mkdirs()
            javaFile.writeText(generator.generate(declaration, library))
            generated++
            logger.lifecycle("FassionFruit: generated ${declaration.qualifiedName} (${library.functions.size} metadata functions)")
        }

        logger.lifecycle("FassionFruit: generated $generated native binding class(es)")
    }

    private fun readMetadata(file: File): List<LibraryMetadata> {
        val root = try {
            JsonSlurper().parse(file) as? Map<*, *>
        } catch (exception: Exception) {
            throw GradleException("Invalid FassionFruit metadata: ${file.absolutePath}", exception)
        } ?: throw GradleException("Invalid FassionFruit metadata root: ${file.absolutePath}")

        val entries = root["libraries"] as? List<*> ?: listOf(root)
        return entries.map { raw ->
            val item = raw as? Map<*, *>
                ?: throw GradleException("Invalid library entry in ${file.absolutePath}")
            val version = (item["version"] as? Number)?.toInt()
            if (version != null && version != 1) {
                throw GradleException("Unsupported FassionFruit metadata version $version in ${file.absolutePath}")
            }
            val abi = item["abi"] as? String
            if (abi != null && abi != "C") {
                throw GradleException("Unsupported native ABI '$abi' for ${file.absolutePath}; only C ABI is supported")
            }
            val name = item["library"] as? String
                ?: item["name"] as? String
                ?: throw GradleException("Missing 'library' in ${file.absolutePath}")
            val functions = item["functions"] as? List<*>
                ?: throw GradleException("Missing 'functions' for $name in ${file.absolutePath}")
            val structures = (item["structures"] as? List<*>).orEmpty()
                .map { parseStructure(it, name) }
            LibraryMetadata(
                name,
                functions.map { parseFunction(it, name) },
                structures
            )
        }
    }

    private fun parseFunction(raw: Any?, library: String): FunctionMetadata {
        val item = raw as? Map<*, *>
            ?: throw GradleException("Invalid function entry for $library")
        val symbol = item["symbol"] as? String
            ?: item["name"] as? String
            ?: throw GradleException("Missing function symbol for $library")
        val name = item["name"] as? String ?: symbol
        val returnType = item["return"] as? String
            ?: item["returnType"] as? String
            ?: throw GradleException("Missing return type for $library.$symbol")
        val parameters = (item["parameters"] as? List<*> ?: emptyList<Any>()).mapIndexed { index, value ->
            val parameter = value as? Map<*, *>
                ?: throw GradleException("Invalid parameter $index for $library.$symbol")
            ParameterMetadata(
                parameter["name"] as? String ?: "arg$index",
                parameter["type"] as? String
                    ?: throw GradleException("Missing type for parameter $index of $library.$symbol")
            )
        }
        return FunctionMetadata(name, symbol, returnType, parameters)
    }

    private fun parseStructure(raw: Any?, library: String): StructureMetadata {
        val item = raw as? Map<*, *>
            ?: throw GradleException("Invalid structure entry for $library")
        val name = item["name"] as? String
            ?: throw GradleException("Missing structure name for $library")
        val kind = item["kind"] as? String ?: "struct"
        val fields = (item["fields"] as? List<*> ?: emptyList<Any>()).mapIndexed { index, value ->
            val field = value as? Map<*, *>
                ?: throw GradleException("Invalid field $index in $library.$name")
            FieldMetadata(
                field["name"] as? String ?: "_$index",
                field["type"] as? String ?: "unsupported"
            )
        }
        return StructureMetadata(
            name,
            kind,
            item["packed"] as? Boolean ?: false,
            fields
        )
    }
}
