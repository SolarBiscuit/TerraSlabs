package com.solarbiscuit.terraslabs.legacy;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import com.solarbiscuit.terraslabs.config.SolConfigPaths;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Moves old config files into config/SolConfig/terraslabs/ and carries settings over from RatSlabs (before 0.4.0).
 *
 * <ul>
 *     <li>0.4.0-0.5.x: config/terraslabs-common.toml, config/terraslabs-client.toml, config/terraslabs/*.json and
 *     &lt;world&gt;/serverconfig/terraslabs-server.toml.</li>
 *     <li>Before 0.4.0 (RatSlabs): the same with ratslabs in place of terraslabs, and older worldgen keys.</li>
 * </ul>
 *
 * <p>Old files are moved, or read once and renamed to *.migrated, so they are never applied twice. COMMON and CLIENT are
 * migrated in the mod constructor, before Forge loads them. SERVER lives in each world's serverconfig/ folder, which is
 * only known once that world loads, so it is migrated when the new file loads (Forge creates it with defaults first).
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
        Path common = SolConfigPaths.resolve(TerraSlabsConfig.COMMON_FILE);
        Path client = SolConfigPaths.resolve(TerraSlabsConfig.CLIENT_FILE);
        // 0.4.0-0.5.x files: same keys, so moving them is enough.
        SolConfigPaths.migrate(dir.resolve(TerraSlabs.MOD_ID + "-common.toml"), common, false);
        SolConfigPaths.migrate(dir.resolve(TerraSlabs.MOD_ID + "-client.toml"), client, false);
        moveFolderContents(dir.resolve(TerraSlabs.MOD_ID), common.getParent());
        // RatSlabs files.
        migrateCommon(dir.resolve(LegacyIds.LEGACY_ID + "-common.toml"), common);
        Path oldClient = dir.resolve(LegacyIds.LEGACY_ID + "-client.toml");
        if (Files.exists(oldClient) && !Files.exists(client)) {
            try {
                Files.createDirectories(client.getParent());
                Files.copy(oldClient, client);
                retire(oldClient);
            } catch (IOException e) {
                LOGGER.error("TerraSlabs: could not migrate {}", oldClient, e);
            }
        }
    }

    /** Moves every file of an old folder that the new folder lacks, then deletes the old folder if it ended up empty. */
    private static void moveFolderContents(Path oldDir, Path newDir) {
        if (!Files.isDirectory(oldDir)) {
            return;
        }
        try (var stream = Files.list(oldDir)) {
            for (Path child : stream.toList()) {
                SolConfigPaths.migrate(child, newDir.resolve(child.getFileName()), Files.isDirectory(child));
            }
        } catch (IOException e) {
            LOGGER.warn("TerraSlabs: could not migrate {}", oldDir, e);
            return;
        }
        try (var stream = Files.list(oldDir)) {
            if (stream.findAny().isEmpty()) {
                Files.delete(oldDir);
            }
        } catch (IOException ignored) {
            // Left behind; harmless.
        }
    }

    private static void migrateCommon(Path oldFile, Path newFile) {
        if (!Files.exists(oldFile) || Files.exists(newFile)) {
            return;
        }
        try {
            Files.createDirectories(newFile.getParent());
        } catch (IOException e) {
            LOGGER.error("TerraSlabs: could not create {}", newFile.getParent(), e);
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
            LOGGER.info("TerraSlabs: migrated {} to {} (disabled dimensions: {})", oldFile.getFileName(), newFile, disabledDimensions);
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

    /**
     * ModConfigEvent.Loading listener: pulls a world's old serverconfig/terraslabs-server.toml (0.4.0-0.5.x) or
     * serverconfig/ratslabs-server.toml into its new serverconfig/SolConfig/terraslabs/terraslabs-server.toml.
     */
    public static void onConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() != TerraSlabsConfig.SERVER_SPEC) {
            return;
        }
        Path newFile = event.getConfig().getFullPath();
        if (newFile == null) {
            return;
        }
        // <world>/serverconfig/SolConfig/terraslabs/terraslabs-server.toml -> <world>/serverconfig
        Path serverConfigDir = newFile.getParent();
        for (int i = 0; i < 2 && serverConfigDir != null; i++) {
            serverConfigDir = serverConfigDir.getParent();
        }
        if (serverConfigDir == null) {
            return;
        }
        boolean changed = false;
        for (String id : new String[]{TerraSlabs.MOD_ID, LegacyIds.LEGACY_ID}) {
            Path oldFile = serverConfigDir.resolve(id + "-server.toml");
            if (!Files.exists(oldFile) || oldFile.equals(newFile)) {
                continue;
            }
            try (CommentedFileConfig old = CommentedFileConfig.of(oldFile)) {
                old.load();
                copyInto(old, "", TerraSlabsConfig.SERVER_SPEC.getValues());
                retire(oldFile);
                changed = true;
                LOGGER.info("TerraSlabs: migrated {} to {}", oldFile, newFile);
            } catch (RuntimeException | IOException e) {
                LOGGER.error("TerraSlabs: could not migrate {}", oldFile, e);
            }
        }
        if (changed) {
            event.getConfig().save();
        }
    }

    /** Copies every value of an old file whose path exists in the spec (converted to the spec's type) into the live config. */
    private static void copyInto(UnmodifiableConfig old, String prefix, UnmodifiableConfig specValues) {
        for (Map.Entry<String, Object> entry : old.valueMap().entrySet()) {
            String path = prefix + entry.getKey();
            if (entry.getValue() instanceof UnmodifiableConfig section) {
                copyInto(section, path + ".", specValues);
            } else if (specValues.get(path) instanceof ForgeConfigSpec.ConfigValue<?> value) {
                setConverted(value, entry.getValue());
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setConverted(ForgeConfigSpec.ConfigValue value, Object raw) {
        Object fallback = value.getDefault();
        Object converted = null;
        if (fallback instanceof Enum<?> e && raw instanceof String s) {
            try {
                converted = Enum.valueOf(e.getDeclaringClass(), s.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Invalid in the old file too; keep the current value.
            }
        } else if (fallback instanceof Boolean && raw instanceof Boolean) {
            converted = raw;
        } else if (fallback instanceof List<?> && raw instanceof List<?> list) {
            converted = new ArrayList<>(list);
        } else if (fallback instanceof Integer && raw instanceof Number n) {
            converted = n.intValue();
        } else if (fallback instanceof Double && raw instanceof Number n) {
            converted = n.doubleValue();
        }
        if (converted != null) {
            value.set(converted);
        }
    }

    /**
     * config/SolConfig/terraslabs/&lt;name&gt;. If only an old config/terraslabs/&lt;name&gt; or config/ratslabs/&lt;name&gt;
     * exists, it is moved (or copied and retired) there first.
     */
    public static Path migratedConfigFile(String name) {
        Path dir = FMLPaths.CONFIGDIR.get();
        Path file = SolConfigPaths.resolve(SolConfigPaths.file(TerraSlabs.MOD_ID, name));
        SolConfigPaths.migrate(dir.resolve(TerraSlabs.MOD_ID).resolve(name), file, false);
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
