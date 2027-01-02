package io.github.fassionfruit.internal;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Resolves platform-specific native library names and paths. */
public final class NativeLibraryResolver {

    private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

    private NativeLibraryResolver() {
    }

    /**
     * Resolves a native library name or path using the default class loader.
     * @param libraryName the library name or path to resolve
     * @return the path to the resolved native library
     * @throws IllegalArgumentException if the name is empty or the library cannot be found
     * @throws UnsupportedOperationException if the current operating system or architecture is unsupported
     */
    public static Path resolve(String libraryName) {
        return resolve(libraryName, NativeLibraryResolver.class.getClassLoader());
    }

    /**
     * Resolves a native library from the filesystem, the Java library path, or a classpath resource.
     * @param libraryName the library name or path to resolve
     * @param classLoader the class loader used to search packaged native resources; {@code null} uses the system class loader
     * @return the path to the resolved native library
     * @throws IllegalArgumentException if the name is empty or the library cannot be found
     * @throws UnsupportedOperationException if the current operating system or architecture is unsupported
     * @throws IllegalStateException if a classpath resource cannot be extracted
     */
    public static Path resolve(String libraryName, ClassLoader classLoader) {
        if (libraryName == null || libraryName.isBlank()) {
            throw new IllegalArgumentException("Library name cannot be empty");
        }

        boolean explicitPath = libraryName.contains("/")
                || libraryName.contains("\\")
                || Path.of(libraryName).isAbsolute();

        String fileName = Path.of(libraryName).getFileName().toString();
        boolean hasExtension = fileName.lastIndexOf('.') > 0;

        String resolvedName = libraryName;

        if (!hasExtension) {
            resolvedName = addPlatformName(libraryName, explicitPath);
        }

        Path path = Path.of(resolvedName).toAbsolutePath().normalize();

        if (Files.isRegularFile(path)) {
            return path;
        }

        if (!explicitPath) {
            for (String directory : System.getProperty("java.library.path").split(
                    File.pathSeparator
            )) {
                Path candidate = Path.of(directory)
                        .resolve(resolvedName)
                        .toAbsolutePath()
                        .normalize();

                if (Files.isRegularFile(candidate)) {
                    return candidate;
                }
            }
        }

        String platformResource = "META-INF/fassionfruit/native/"
                + platformDirectory() + "/" + Path.of(resolvedName).getFileName();
        String legacyResource = "native/" + resolvedName;
        InputStream resource = getResource(classLoader, platformResource);

        if (resource == null) {
            resource = getResource(classLoader, legacyResource);
        }

        if (resource != null) {
            return extractResource(
                    resource,
                    Path.of(resolvedName).getFileName().toString()
            );
        }

        throw new IllegalArgumentException(
                "Native library not found: " + resolvedName
        );
    }


    private static InputStream getResource(ClassLoader classLoader, String name) {
        return classLoader == null
                ? ClassLoader.getSystemResourceAsStream(name)
                : classLoader.getResourceAsStream(name);
    }

    private static String platformDirectory() {
        return normalizeOs(OS) + "-"
                + normalizeArchitecture(System.getProperty("os.arch", ""));
    }

    private static String normalizeOs(String value) {
        String os = value.toLowerCase(Locale.ROOT);
        if (os.contains("mac") || os.contains("darwin")) {
            return "macos";
        }
        if (os.contains("win")) {
            return "windows";
        }
        if (os.contains("linux")) {
            return "linux";
        }
        throw new UnsupportedOperationException(
                "Unsupported operating system: " + value
        );
    }

    private static String normalizeArchitecture(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "amd64", "x86_64", "x64" -> "x86_64";
            case "arm64", "aarch64" -> "aarch64";
            case "i386", "i486", "i586", "i686", "x86" -> "x86";
            case "arm", "arm32", "armv7", "armv7l" -> "arm";
            case "riscv64" -> "riscv64";
            default -> throw new UnsupportedOperationException(
                    "Unsupported native architecture: " + value
            );
        };
    }

    private static Path extractResource(InputStream resource, String fileName) {
        try (resource) {
            String suffix = fileName.contains(".")
                    ? fileName.substring(fileName.lastIndexOf('.'))
                    : ".native";
            Path extracted = Files.createTempFile("fassionfruit-", suffix);
            Files.copy(resource, extracted, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            extracted.toFile().deleteOnExit();
            return extracted;
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Failed to extract native library resource: " + fileName,
                    exception
            );
        }
    }

    private static String addPlatformName(String name, boolean explicitPath) {
        String normalizedOs = normalizeOs(OS);
        if (normalizedOs.equals("macos")) {
            if (!explicitPath && !name.substring(name.lastIndexOf('/') + 1).startsWith("lib")) {
                name = addLibPrefix(name);
            }

            return name + ".dylib";
        }

        if (normalizedOs.equals("windows")) {
            return name + ".dll";
        }

        if (normalizedOs.equals("linux")) {
            if (!explicitPath && !name.substring(name.lastIndexOf('/') + 1).startsWith("lib")) {
                name = addLibPrefix(name);
            }

            return name + ".so";
        }

        throw new UnsupportedOperationException(
                "Unsupported operating system: " + OS
        );
    }

    private static String addLibPrefix(String name) {
        int separator = Math.max(
                name.lastIndexOf('/'),
                name.lastIndexOf('\\')
        );

        return name.substring(0, separator + 1)
                + "lib"
                + name.substring(separator + 1);
    }
}
