package com.solarbiscuit.terraslabs;

import com.solarbiscuit.terraslabs.config.SolConfigPaths;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.function.Supplier;

/**
 * Files (see TerraSlabs#registerConfigs): config/SolConfig/terraslabs/terraslabs-common.toml (worldgen),
 * &lt;world&gt;/serverconfig/SolConfig/terraslabs/terraslabs-server.toml (gameplay, synced to clients) and
 * config/SolConfig/terraslabs/terraslabs-client.toml.
 */
public final class TerraSlabsConfig {
    public enum HalfBreakMode { ALWAYS, ONLY_WHEN_SNEAKING, ONLY_WHEN_NOT_SNEAKING, NEVER }

    /** Relative to config/ (COMMON, CLIENT) or to the world's serverconfig/ (SERVER). */
    public static final String COMMON_FILE = SolConfigPaths.file(TerraSlabs.MOD_ID, TerraSlabs.MOD_ID + "-common.toml");
    public static final String SERVER_FILE = SolConfigPaths.file(TerraSlabs.MOD_ID, TerraSlabs.MOD_ID + "-server.toml");
    public static final String CLIENT_FILE = SolConfigPaths.file(TerraSlabs.MOD_ID, TerraSlabs.MOD_ID + "-client.toml");

    // COMMON: worldgen. "enabled" is read when biome modifiers are applied; the rest when the server starts (TerrainSlabMap).
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED_DIMENSIONS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED_BIOMES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED_SOURCES;
    public static final ForgeConfigSpec.BooleanValue CORNER_FILL;
    public static final ForgeConfigSpec.DoubleValue SLAB_CHANCE;
    public static final ForgeConfigSpec.BooleanValue SNOWY_SLABS;
    public static final ForgeConfigSpec.BooleanValue VEGETATION_ON_SLABS;
    public static final ForgeConfigSpec.BooleanValue SURFACE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue CAVE_FLOORS;
    public static final ForgeConfigSpec.BooleanValue CAVE_CEILINGS;
    public static final ForgeConfigSpec.IntValue CAVE_MIN_Y;
    public static final ForgeConfigSpec.IntValue CAVE_MAX_Y;
    public static final ForgeConfigSpec.DoubleValue CAVE_CHANCE;
    public static final ForgeConfigSpec.BooleanValue CEILING_DIM_FLOORS;
    public static final ForgeConfigSpec.BooleanValue CEILING_DIM_CEILINGS;

    // SERVER: gameplay, synced to clients so both sides agree on shapes and placement.
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final ForgeConfigSpec.EnumValue<HalfBreakMode> HALF_BREAK_MODE;
    public static final ForgeConfigSpec.BooleanValue ALLOW_MIXING;
    public static final ForgeConfigSpec.BooleanValue LIGHTS_ON_SLABS;
    public static final ForgeConfigSpec.BooleanValue PLANTS_ON_SLABS;
    public static final ForgeConfigSpec.BooleanValue DECORATIONS_ON_SLABS;
    public static final ForgeConfigSpec.BooleanValue GRAVITY_SLABS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXTRA_LOWERS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXTRA_RAISES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXTRA_STACKS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> NEVER_OFFSET;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> SLAB_EQUIVALENTS;

    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final ForgeConfigSpec.BooleanValue HIGHLIGHT_HALF;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Natural terrain slab generation. Changes apply to newly generated chunks after a restart.").push("worldgen");
        ENABLED = b.comment("Generate terrain slabs at all. When off the feature is never added to any biome and nothing below matters.")
                .define("enabled", true);
        DISABLED_DIMENSIONS = b.comment(
                        "Supported dimensions (built-in slab sources for their terrain):",
                        "  minecraft:overworld        - vanilla, Biomes O' Plenty, Atmospheric, Twigs terrain",
                        "  minecraft:the_nether       - netherrack, nylium, soul sand/soil, basalt, blackstone",
                        "  minecraft:the_end          - end stone (and BOP end stones)",
                        "  aether:the_aether          - The Aether and Deep Aether",
                        "  undergarden:undergarden    - The Undergarden",
                        "  deeperdarker:otherside     - Deeper and Darker",
                        "  ad_astra:moon, ad_astra:mars, ad_astra:venus, ad_astra:glacio - Ad Astra",
                        "Any other dimension, vanilla or modded, also gets slabs wherever its terrain uses a block that has a slab",
                        "(add more source blocks in config/SolConfig/terraslabs/extra_sources.json).",
                        "",
                        "Dimension ids listed here (e.g. \"minecraft:the_nether\", \"deeperdarker:otherside\") never get terrain slabs.")
                .defineListAllowEmpty("disabledDimensions", List.of(), o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
        DISABLED_BIOMES = b.comment("Biomes that never get terrain slabs. Each entry is one of:",
                        "  \"minecraft:mushroom_fields\"                      a biome, in every dimension",
                        "  \"#minecraft:is_ocean\"                            a biome tag, in every dimension",
                        "  \"minecraft:overworld|minecraft:desert\"           a biome, only in that dimension",
                        "  \"minecraft:the_nether|#minecraft:is_nether\"      a biome tag, only in that dimension",
                        "Checked per placed slab, and only in dimensions that have entries, so an empty list costs nothing.")
                .defineListAllowEmpty("disabledBiomes", List.of(), TerraSlabsConfig::validBiomeEntry);
        DISABLED_SOURCES = b.comment("Source block ids (e.g. \"minecraft:gravel\") that never get a generated slab.")
                .defineListAllowEmpty("disabledSources", List.of(), o -> o instanceof String);
        CORNER_FILL = b.comment("Also place slabs on inside corners that only touch a step diagonally.").define("cornerFill", true);
        SLAB_CHANCE = b.comment("Share of candidate steps that get a slab (1.0 = every step, 0.5 = about half).",
                        "Decided by block position, so the same seed always gives the same slabs.")
                .defineInRange("slabChance", 1.0, 0.0, 1.0);
        SNOWY_SLABS = b.comment("Grass, podzol and mycelium slabs get the snowy look in biomes cold enough to snow.").define("snowySlabs", true);
        VEGETATION_ON_SLABS = b.comment("Flowers, grass, crops and other plants from vanilla and modded features (Farmer's Delight wild crops,",
                        "berry bushes...) may generate on terrain slabs wherever they would on the full block. Full blocks such as",
                        "pumpkins are never placed on a slab, where they would float half a block above it.")
                .define("vegetationOnSlabs", true);

        b.comment("Slabs at the foot of one-block steps on the surface of open-sky dimensions (Overworld, Aether, End...).").push("surface");
        SURFACE_ENABLED = b.define("enabled", true);
        b.pop();

        b.comment("Slabs inside caves of open-sky dimensions. The scan skips every 16x16x16 section without air,",
                "so solid rock and flooded areas cost next to nothing.").push("caves");
        CAVE_FLOORS = b.comment("Slabs at the foot of one-block steps on cave floors.").define("floors", true);
        CAVE_CEILINGS = b.comment("Top slabs under one-block steps of cave ceilings (stone, deepslate, tuff... never sand,",
                "gravel or grass). Off by default.").define("ceilings", false);
        CAVE_MIN_Y = b.comment("Lowest y that gets cave slabs (clamped to the world's height).").defineInRange("minY", -64, -2032, 2032);
        CAVE_MAX_Y = b.comment("Highest y that gets cave slabs (clamped to the world's height; the surface itself is never a cave).")
                .defineInRange("maxY", 320, -2032, 2032);
        CAVE_CHANCE = b.comment("Share of candidate cave steps that get a slab, on top of slabChance.").defineInRange("chance", 1.0, 0.0, 1.0);
        b.pop();

        b.comment("Dimensions with a ceiling (the Nether, the Undergarden...).").push("ceilingDimensions");
        CEILING_DIM_FLOORS = b.comment("Slabs at the foot of one-block steps on floors.").define("floors", true);
        CEILING_DIM_CEILINGS = b.comment("Top slabs under one-block steps of ceilings. Off by default.").define("ceilings", false);
        b.pop();

        b.pop();
        COMMON_SPEC = b.build();

        b = new ForgeConfigSpec.Builder();
        b.push("slabs");
        HALF_BREAK_MODE = b.comment("When breaking a double or mixed slab removes only the half you are looking at.")
                .defineEnum("halfBreakMode", HalfBreakMode.ALWAYS);
        ALLOW_MIXING = b.comment("Place a slab of a different kind into the free half of a single slab.").define("allowMixing", true);
        LIGHTS_ON_SLABS = b.comment("Torches, lanterns, candles, chains, rods, redstone, rails, fences and similar sit on bottom slabs and hang under top slabs.")
                .define("lightsOnSlabs", true);
        PLANTS_ON_SLABS = b.comment("Grass, flowers, mushrooms, crops, double plants, cane, cactus and similar sit on bottom slabs.")
                .define("plantsOnSlabs", true);
        DECORATIONS_ON_SLABS = b.comment("Signs, banners, heads, bells, hanging signs, cakes, turtle and sniffer eggs, pointed dripstone",
                        "and big dripleaf sit on bottom slabs (or hang under top slabs).")
                .define("decorationsOnSlabs", true);
        GRAVITY_SLABS = b.comment("Sand and gravel slabs fall like their full blocks.").define("gravitySlabs", true);
        b.pop();

        b.comment("Extra blocks for modpacks, on top of the terraslabs:* block tags. Entries are block ids (\"mod:block\") or",
                "block tags (\"#mod:tag\"). Applied after a reload (/reload or restart).").push("blocks");
        EXTRA_LOWERS = b.comment("Sit half a block lower on bottom slabs (same as the terraslabs:lowers_on_slabs tag).")
                .defineListAllowEmpty("lowersOnSlabs", List.of(), TerraSlabsConfig::validBlockEntry);
        EXTRA_RAISES = b.comment("Hang half a block higher under top slabs (terraslabs:raises_under_slabs).")
                .defineListAllowEmpty("raisesUnderSlabs", List.of(), TerraSlabsConfig::validBlockEntry);
        EXTRA_STACKS = b.comment("Also move when the block they rest on is moved, e.g. the top half of a tall plant (terraslabs:stacks_on_slabs).")
                .defineListAllowEmpty("stacksOnSlabs", List.of(), TerraSlabsConfig::validBlockEntry);
        NEVER_OFFSET = b.comment("Never sit on or hang from slabs, whatever else says so (terraslabs:never_offset).")
                .defineListAllowEmpty("neverOffset", List.of(), TerraSlabsConfig::validBlockEntry);
        SLAB_EQUIVALENTS = b.comment("Other mods' slabs that stand for a full block when deciding whether a plant or decoration may rest on them,",
                        "as \"slab=full\" (e.g. \"vinery:grass_slab=minecraft:grass_block\"). TerraSlabs' own slabs never need this.")
                .defineListAllowEmpty("slabEquivalents", List.of(), TerraSlabsConfig::validEquivalent);
        b.pop();
        SERVER_SPEC = b.build();

        b = new ForgeConfigSpec.Builder();
        HIGHLIGHT_HALF = b.comment("Outline only the half of a double slab that will break.").define("highlightHalf", true);
        CLIENT_SPEC = b.build();
    }

    private TerraSlabsConfig() {
    }

    private static boolean validId(String s) {
        return ResourceLocation.tryParse(s.startsWith("#") ? s.substring(1) : s) != null;
    }

    private static boolean validBlockEntry(Object o) {
        return o instanceof String s && validId(s);
    }

    private static boolean validBiomeEntry(Object o) {
        if (!(o instanceof String s)) {
            return false;
        }
        int bar = s.indexOf('|');
        return bar < 0 ? validId(s) : ResourceLocation.tryParse(s.substring(0, bar)) != null && validId(s.substring(bar + 1));
    }

    private static boolean validEquivalent(Object o) {
        if (!(o instanceof String s)) {
            return false;
        }
        int eq = s.indexOf('=');
        return eq > 0 && ResourceLocation.tryParse(s.substring(0, eq).trim()) != null && ResourceLocation.tryParse(s.substring(eq + 1).trim()) != null;
    }

    /** Config values throw before their file is loaded; tag reloads can happen before that. */
    public static <T> T getOr(Supplier<T> value, T fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    public static boolean worldgenEnabled() {
        return getOr(ENABLED::get, true);
    }
}
