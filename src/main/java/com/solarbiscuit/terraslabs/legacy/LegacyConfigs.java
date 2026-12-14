package com.solarbiscuit.terraslabs.legacy;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Carries settings over from RatSlabs (before 0.4.0). Each old file is read once, its values are written to the new
 * terraslabs file, and the old file is renamed to *.migrated so it is never applied twice.
 *
 * <p>COMMON and CLIENT live in config/ and are migrated in the mod constructor, before Forge loads them. SERVER lives in
 * each world's serverconfig/ folder, which is only known once that world loads, so it is migrated when the new file
 * loads (Forge creates it with defaults first).
 */
public final class LegacyConfigs {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MIGRATED = ".migrated";

    /** Old per-dimension toggles in [worldgen] and the dimension each one covered. */
    private static final String[][] OLD_DIMENSION_TOGGLES = {
            {"overworld", "minecraft:overworld"},
            {"nether", "minecraft:the_nether"},
            {"end", "minecraft:the_end"},
            {"aether", "aether:the_aether"},
            {"undergarden", "undergarden:undergarden"}
    };

    private LegacyConfigs() {
    }

    /** Call from the mod constructor, before the configs are registered. */
    public static void migrateBeforeLoad() {
        Path dir = FMLPaths.CONFIGDIR.get();
        migrateCommon(dir.resolve(LegacyIds.LEGACY_ID + "-common.toml"), dir.resolve(TerraSlabs.MOD_ID + "-common.toml"));
        // The client file's keys are unchanged: moving it over is enough.
        Path oldClient = dir.resolve(LegacyIds.LEGACY_ID + "-client.toml");
        Path newClient = dir.resolve(TerraSlabs.MOD_ID + "-client.toml");
        if (Files.exists(oldClient) && !Files.exists(newClient)) {
            try {
                Files.copy(oldClient, newClient);
                retire(oldClient);
            } catch (IOException e) {
                LOGGER.error("TerraSlabs: could not migrate {}", oldClient, e);
            }
        }
    }

    private static void migrateCommon(Path oldFile, Path newFile) {
        if (!Files.exists(oldFile) || Files.exists(newFile)) {
            return;
        }
        try (CommentedFileConfig old = CommentedFileConfig.of(oldFile); CommentedFileConfig fresh = CommentedFileConfig.of(newFile)) {
            old.load();
            List<String> disabledDimensions = new ArrayList<>();
            for (String[] toggle : OLD_DIMENSION_TOGGLES) {
                if (Boolean.FALSE.equals(old.get("worldgen." + toggle[0]))) {
                    disabledDimensions.add(toggle[1]);
                }
            }
            fresh.set("worldgen.disabledDimensions", disabledDimensions);
            copy(old, fresh, "worldgen.cornerFill");
            copy(old, fresh, "worldgen.disabledSources");
            fresh.save();
            retire(oldFile);
            LOGGER.info("TerraSlabs: migrated {} to {} (disabled dimensions: {})", oldFile.getFileName(), newFile.getFileName(), disabledDimensions);
        } catch (RuntimeException | IOException e) {
            LOGGER.error("TerraSlabs: could not migrate {}", oldFile, e);
        }
    }

    private static void copy(CommentedFileConfig from, CommentedFileConfig to, String path) {
        Object value = from.get(path);
        if (value != null) {
            to.set(path, value);
        }
    }

    /** ModConfigEvent.Loading listener: pulls a world's old ratslabs-server.toml into its new terraslabs-server.toml. */
    public static void onConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() != TerraSlabsConfig.SERVER_SPEC) {
            return;
        }
        Path newFile = event.getConfig().getFullPath();
        if (newFile == null) {
            return;
        }
        Path oldFile = newFile.resolveSibling(LegacyIds.LEGACY_ID + "-server.toml");
        if (!Files.exists(oldFile)) {
            return;
        }
        try (CommentedFileConfig old = CommentedFileConfig.of(oldFile)) {
            old.load();
            String mode = old.get("slabs.halfBreakMode");
            if (mode != null) {
                try {
                    TerraSlabsConfig.HALF_BREAK_MODE.set(TerraSlabsConfig.HalfBreakMode.valueOf(mode.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                    // Invalid in the old file too; keep the default.
                }
            }
            setIfPresent(old, "slabs.allowMixing", TerraSlabsConfig.ALLOW_MIXING::set);
            setIfPresent(old, "slabs.lightsOnSlabs", TerraSlabsConfig.LIGHTS_ON_SLABS::set);
            setIfPresent(old, "slabs.plantsOnSlabs", TerraSlabsConfig.PLANTS_ON_SLABS::set);
            setIfPresent(old, "slabs.gravitySlabs", TerraSlabsConfig.GRAVITY_SLABS::set);
            event.getConfig().save();
            retire(oldFile);
            LOGGER.info("TerraSlabs: migrated {}", oldFile);
        } catch (RuntimeException | IOException e) {
            LOGGER.error("TerraSlabs: could not migrate {}", oldFile, e);
        }
    }

    private static void setIfPresent(CommentedFileConfig old, String path, Consumer<Boolean> setter) {
        Object value = old.get(path);
        if (value instanceof Boolean b) {
            setter.accept(b);
        }
    }

    /**
     * config/terraslabs/&lt;name&gt;: if only the old config/ratslabs/&lt;name&gt; exists, it is copied over first (and the old
     * one retired).
     */
    public static Path migratedConfigFile(String name) {
        Path dir = FMLPaths.CONFIGDIR.get();
        Path file = dir.resolve(TerraSlabs.MOD_ID).resolve(name);
        Path old = dir.resolve(LegacyIds.LEGACY_ID).resolve(name);
        if (!Files.exists(file) && Files.exists(old)) {
            try {
                Files.createDirectories(file.getParent());
                Files.copy(old, file);
                retire(old);
                LOGGER.info("TerraSlabs: migrated {} to {}", old, file);
            } catch (IOException e) {
                LOGGER.error("TerraSlabs: could not migrate {}", old, e);
            }
        }
        return file;
    }

    private static void retire(Path oldFile) throws IOException {
        Path target = oldFile.resolveSibling(oldFile.getFileName() + MIGRATED);
        Files.deleteIfExists(target);
        Files.move(oldFile, target);
    }
}
