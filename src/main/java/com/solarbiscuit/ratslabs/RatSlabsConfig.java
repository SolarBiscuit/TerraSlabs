package com.solarbiscuit.ratslabs;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.function.Supplier;

public final class RatSlabsConfig {
    public enum HalfBreakMode { ALWAYS, ONLY_WHEN_SNEAKING, ONLY_WHEN_NOT_SNEAKING, NEVER }

    // COMMON: read when biome modifiers are applied, so a disabled dimension never gets the feature at all.
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final ForgeConfigSpec.BooleanValue OVERWORLD;
    public static final ForgeConfigSpec.BooleanValue NETHER;
    public static final ForgeConfigSpec.BooleanValue END;
    public static final ForgeConfigSpec.BooleanValue AETHER;
    public static final ForgeConfigSpec.BooleanValue UNDERGARDEN;
    public static final ForgeConfigSpec.BooleanValue CORNER_FILL;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED_SOURCES;

    // SERVER: gameplay, synced to clients so both sides agree on shapes and placement.
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final ForgeConfigSpec.EnumValue<HalfBreakMode> HALF_BREAK_MODE;
    public static final ForgeConfigSpec.BooleanValue ALLOW_MIXING;
    public static final ForgeConfigSpec.BooleanValue LIGHTS_ON_SLABS;
    public static final ForgeConfigSpec.BooleanValue PLANTS_ON_SLABS;
    public static final ForgeConfigSpec.BooleanValue GRAVITY_SLABS;

    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final ForgeConfigSpec.BooleanValue HIGHLIGHT_HALF;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Natural terrain slab generation. Changes apply to newly generated chunks after a restart.").push("worldgen");
        OVERWORLD = b.define("overworld", true);
        NETHER = b.define("nether", true);
        END = b.define("end", true);
        AETHER = b.comment("Needs The Aether.").define("aether", true);
        UNDERGARDEN = b.comment("Needs The Undergarden.").define("undergarden", true);
        CORNER_FILL = b.comment("Also place slabs on inside corners that only touch a step diagonally.").define("cornerFill", true);
        DISABLED_SOURCES = b.comment("Source block ids (e.g. \"minecraft:gravel\") that never get a generated slab.")
                .defineListAllowEmpty("disabledSources", List.of(), o -> o instanceof String);
        b.pop();
        COMMON_SPEC = b.build();

        b = new ForgeConfigSpec.Builder();
        b.push("slabs");
        HALF_BREAK_MODE = b.comment("When breaking a double or mixed slab removes only the half you are looking at.")
                .defineEnum("halfBreakMode", HalfBreakMode.ALWAYS);
        ALLOW_MIXING = b.comment("Place a slab of a different kind into the free half of a single slab.").define("allowMixing", true);
        LIGHTS_ON_SLABS = b.comment("Torches, lanterns, candles, chains, rods and similar sit on bottom slabs and hang under top slabs.")
                .define("lightsOnSlabs", true);
        PLANTS_ON_SLABS = b.comment("Grass, flowers, mushrooms, double plants, cane, cactus and similar sit on bottom slabs.")
                .define("plantsOnSlabs", true);
        GRAVITY_SLABS = b.comment("Sand and gravel slabs fall like their full blocks.").define("gravitySlabs", true);
        b.pop();
        SERVER_SPEC = b.build();

        b = new ForgeConfigSpec.Builder();
        HIGHLIGHT_HALF = b.comment("Outline only the half of a double slab that will break.").define("highlightHalf", true);
        CLIENT_SPEC = b.build();
    }

    private RatSlabsConfig() {
    }

    /** Config values throw before their file is loaded; tag reloads can happen before that. */
    public static <T> T getOr(Supplier<T> value, T fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    public static boolean worldgenEnabled(String dimension) {
        return switch (dimension) {
            case "overworld" -> getOr(OVERWORLD::get, true);
            case "nether" -> getOr(NETHER::get, true);
            case "end" -> getOr(END::get, true);
            case "aether" -> getOr(AETHER::get, true);
            case "undergarden" -> getOr(UNDERGARDEN::get, true);
            default -> false;
        };
    }
}
