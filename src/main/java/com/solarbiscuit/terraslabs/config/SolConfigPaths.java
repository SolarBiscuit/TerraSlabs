package com.solarbiscuit.terraslabs.config;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * On-disk layout shared by SolarBiscuit mods: {@code config/SolConfig/<mod>/...} (server configs:
 * {@code <world>/serverconfig/SolConfig/<mod>/...}). A small copy of RatLib's helper, so TerraSlabs stays standalone.
 * Call the migrate helpers before {@code registerConfig} so existing files keep their values.
 */
public final class SolConfigPaths {
    public static final String ROOT = "SolConfig";
    private static final Logger LOGGER = LogUtils.getLogger();

    private SolConfigPaths() {
    }

    /** "SolConfig/&lt;folder&gt;", relative to the config (or serverconfig) folder. */
    public static String folder(String folder) {
        return ROOT + "/" + folder;
    }

    /** "SolConfig/&lt;folder&gt;/&lt;fileName&gt;", relative to the config (or serverconfig) folder. */
    public static String file(String folder, String fileName) {
        return folder(folder) + "/" + fileName;
    }

    public static Path resolve(String relative) {
        return FMLPaths.CONFIGDIR.get().resolve(relative);
    }

    /** Moves config/&lt;oldRelative&gt; to config/&lt;newRelative&gt; unless the new file already exists. */
    public static void migrateFile(String oldRelative, String newRelative) {
        migrate(resolve(oldRelative), resolve(newRelative), false);
    }

    /** Moves a whole folder, unless the new folder already exists. */
    public static void migrateDirectory(String oldRelative, String newRelative) {
        migrate(resolve(oldRelative), resolve(newRelative), true);
    }

    /** Moves source to dest when source exists (file or folder, as asked) and dest does not. */
    public static void migrate(Path source, Path dest, boolean directory) {
        if (Files.exists(dest) || (directory ? !Files.isDirectory(source) : !Files.isRegularFile(source))) {
            return;
        }
        try {
            Path parent = dest.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.move(source, dest);
            LOGGER.info("TerraSlabs: moved config {} to {}", source, dest);
        } catch (IOException moveFailed) {
            try {
                copyRecursive(source, dest);
                deleteRecursive(source);
                LOGGER.info("TerraSlabs: copied config {} to {}", source, dest);
            } catch (IOException copyFailed) {
                LOGGER.warn("TerraSlabs: could not migrate config {} to {}: {}", source, dest, copyFailed.toString());
            }
        }
    }

    private static void copyRecursive(Path source, Path dest) throws IOException {
        if (Files.isDirectory(source)) {
            Files.createDirectories(dest);
            try (var stream = Files.list(source)) {
                for (Path child : stream.toList()) {
                    copyRecursive(child, dest.resolve(child.getFileName()));
                }
            }
            return;
        }
        Path parent = dest.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.copy(source, dest, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void deleteRecursive(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            try (var stream = Files.list(path)) {
                for (Path child : stream.toList()) {
                    deleteRecursive(child);
                }
            }
        }
        Files.deleteIfExists(path);
    }
}
