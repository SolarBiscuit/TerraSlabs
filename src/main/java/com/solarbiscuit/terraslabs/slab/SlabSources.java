package com.solarbiscuit.terraslabs.slab;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.legacy.LegacyConfigs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.javafmlmod.FMLModContainer;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The natural blocks that get slabs, and the existing slabs that worldgen reuses. */
public final class SlabSources {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final List<SlabSource> BUILT_IN = List.of(
            // Vanilla overworld
            SlabSource.spreading("minecraft:grass_block", "minecraft:dirt").withTillsTo("minecraft:farmland"),
            SlabSource.spreading("minecraft:mycelium", "minecraft:dirt"),
            SlabSource.decaying("minecraft:podzol", "minecraft:dirt"),
            SlabSource.plain("minecraft:dirt").withTillsTo("minecraft:farmland"),
            SlabSource.plain("minecraft:coarse_dirt").withTillsTo("minecraft:dirt"),
            SlabSource.plain("minecraft:rooted_dirt").withTillsTo("minecraft:dirt"),
            SlabSource.plain("minecraft:mud"),
            SlabSource.plain("minecraft:packed_mud"),
            SlabSource.plain("minecraft:clay"),
            SlabSource.plain("minecraft:moss_block", SlabSource.Tool.HOE),
            SlabSource.plain("minecraft:sand"),
            SlabSource.plain("minecraft:red_sand"),
            SlabSource.plain("minecraft:gravel"),
            SlabSource.plain("minecraft:snow_block"),
            SlabSource.plain("minecraft:packed_ice"),
            SlabSource.plain("minecraft:blue_ice"),
            SlabSource.plain("minecraft:calcite"),
            SlabSource.plain("minecraft:tuff"),
            SlabSource.plain("minecraft:dripstone_block"),
            SlabSource.plain("minecraft:deepslate"),
            SlabSource.plain("minecraft:terracotta"),
            SlabSource.plain("minecraft:white_terracotta"),
            SlabSource.plain("minecraft:orange_terracotta"),
            SlabSource.plain("minecraft:magenta_terracotta"),
            SlabSource.plain("minecraft:light_blue_terracotta"),
            SlabSource.plain("minecraft:yellow_terracotta"),
            SlabSource.plain("minecraft:lime_terracotta"),
            SlabSource.plain("minecraft:pink_terracotta"),
            SlabSource.plain("minecraft:gray_terracotta"),
            SlabSource.plain("minecraft:light_gray_terracotta"),
            SlabSource.plain("minecraft:cyan_terracotta"),
            SlabSource.plain("minecraft:purple_terracotta"),
            SlabSource.plain("minecraft:blue_terracotta"),
            SlabSource.plain("minecraft:brown_terracotta"),
            SlabSource.plain("minecraft:green_terracotta"),
            SlabSource.plain("minecraft:red_terracotta"),
            SlabSource.plain("minecraft:black_terracotta"),
            // Vanilla nether and end
            SlabSource.decaying("minecraft:crimson_nylium", "minecraft:netherrack"),
            SlabSource.decaying("minecraft:warped_nylium", "minecraft:netherrack"),
            SlabSource.plain("minecraft:netherrack"),
            SlabSource.plain("minecraft:soul_sand"),
            SlabSource.plain("minecraft:soul_soil"),
            SlabSource.plain("minecraft:basalt"),
            SlabSource.plain("minecraft:smooth_basalt"),
            SlabSource.plain("minecraft:end_stone"),
            // Vanilla deep dark (and the Otherside)
            SlabSource.plain("minecraft:sculk", SlabSource.Tool.HOE),
            // Biomes O' Plenty
            SlabSource.spreading("biomesoplenty:origin_grass_block", "minecraft:dirt").withTillsTo("minecraft:farmland"),
            SlabSource.plain("biomesoplenty:white_sand"),
            SlabSource.plain("biomesoplenty:orange_sand"),
            SlabSource.plain("biomesoplenty:black_sand"),
            SlabSource.plain("biomesoplenty:mossy_black_sand"),
            SlabSource.plain("biomesoplenty:dried_salt"),
            SlabSource.plain("biomesoplenty:brimstone", SlabSource.Tool.PICKAXE),
            SlabSource.plain("biomesoplenty:flesh", SlabSource.Tool.HOE),
            SlabSource.plain("biomesoplenty:porous_flesh", SlabSource.Tool.HOE),
            SlabSource.plain("biomesoplenty:algal_end_stone", SlabSource.Tool.PICKAXE),
            SlabSource.plain("biomesoplenty:null_end_stone", SlabSource.Tool.PICKAXE),
            SlabSource.plain("biomesoplenty:unmapped_end_stone", SlabSource.Tool.PICKAXE),
            // Atmospheric
            SlabSource.plain("atmospheric:arid_sand"),
            SlabSource.plain("atmospheric:red_arid_sand"),
            SlabSource.decaying("atmospheric:crustose", "minecraft:dirt"),
            // The Aether and Deep Aether
            SlabSource.spreading("aether:aether_grass_block", "aether:aether_dirt").withTillsTo("aether:aether_farmland"),
            SlabSource.decaying("aether:enchanted_aether_grass_block", "aether:aether_dirt"),
            SlabSource.plain("aether:aether_dirt", SlabSource.Tool.SHOVEL).withTillsTo("aether:aether_farmland"),
            SlabSource.plain("aether:quicksoil", SlabSource.Tool.SHOVEL),
            SlabSource.spreading("deep_aether:golden_heights_grass_block", "aether:aether_dirt").withTillsTo("aether:aether_farmland"),
            SlabSource.plain("deep_aether:aether_coarse_dirt", SlabSource.Tool.SHOVEL),
            SlabSource.plain("deep_aether:aether_mud", SlabSource.Tool.SHOVEL),
            SlabSource.plain("deep_aether:packed_aether_mud", SlabSource.Tool.PICKAXE),
            SlabSource.plain("deep_aether:aether_moss_block", SlabSource.Tool.HOE),
            // The Undergarden
            SlabSource.spreading("undergarden:deepturf_block", "undergarden:deepsoil").withTillsTo("undergarden:deepsoil_farmland"),
            SlabSource.decaying("undergarden:frozen_deepturf_block", "undergarden:deepsoil"),
            SlabSource.decaying("undergarden:ashen_deepturf_block", "undergarden:deepsoil"),
            SlabSource.plain("undergarden:deepsoil", SlabSource.Tool.SHOVEL).withTillsTo("undergarden:deepsoil_farmland"),
            SlabSource.plain("undergarden:coarse_deepsoil", SlabSource.Tool.SHOVEL).withTillsTo("undergarden:deepsoil"),
            SlabSource.plain("undergarden:sediment", SlabSource.Tool.SHOVEL),
            // Deeper and Darker (the Otherside)
            SlabSource.plain("deeperdarker:echo_soil", SlabSource.Tool.SHOVEL),
            SlabSource.plain("deeperdarker:sculk_grime", SlabSource.Tool.SHOVEL),
            SlabSource.plain("deeperdarker:gloomy_sculk", SlabSource.Tool.HOE),
            SlabSource.plain("deeperdarker:blooming_sculk_stone", SlabSource.Tool.PICKAXE),
            // Ad Astra (Moon, Mars, Venus, Glacio); ids from its 1.20.1 source, not tested in game
            SlabSource.plain("ad_astra:moon_sand"),
            SlabSource.plain("ad_astra:mars_sand"),
            SlabSource.plain("ad_astra:venus_sand"),
            SlabSource.plain("ad_astra:venus_sandstone", SlabSource.Tool.PICKAXE),
            SlabSource.plain("ad_astra:permafrost"),
            // Twigs
            SlabSource.plain("twigs:silt", SlabSource.Tool.SHOVEL),
            SlabSource.plain("twigs:rocky_dirt", SlabSource.Tool.SHOVEL),
            // Farmland slabs (made with a hoe, never generated)
            SlabSource.farmland("minecraft:farmland", "minecraft:dirt"),
            SlabSource.farmland("aether:aether_farmland", "aether:aether_dirt"),
            SlabSource.farmland("undergarden:deepsoil_farmland", "undergarden:deepsoil")
    );

    /**
     * Natural blocks whose own slab is used by worldgen as-is. Kept in source order: it feeds generated tag files, and
     * Map.of/Map.ofEntries iterate in an order that changes from one JVM launch to the next.
     */
    private static final Map<String, String> REUSE = ordered(
            "minecraft:stone", "minecraft:stone_slab",
            "minecraft:cobblestone", "minecraft:cobblestone_slab",
            "minecraft:mossy_cobblestone", "minecraft:mossy_cobblestone_slab",
            "minecraft:andesite", "minecraft:andesite_slab",
            "minecraft:diorite", "minecraft:diorite_slab",
            "minecraft:granite", "minecraft:granite_slab",
            "minecraft:sandstone", "minecraft:sandstone_slab",
            "minecraft:red_sandstone", "minecraft:red_sandstone_slab",
            "minecraft:smooth_sandstone", "minecraft:smooth_sandstone_slab",
            "minecraft:blackstone", "minecraft:blackstone_slab",
            "minecraft:cobbled_deepslate", "minecraft:cobbled_deepslate_slab",
            "minecraft:prismarine", "minecraft:prismarine_slab",
            "biomesoplenty:white_sandstone", "biomesoplenty:white_sandstone_slab",
            "biomesoplenty:orange_sandstone", "biomesoplenty:orange_sandstone_slab",
            "biomesoplenty:black_sandstone", "biomesoplenty:black_sandstone_slab",
            "atmospheric:arid_sandstone", "atmospheric:arid_sandstone_slab",
            "atmospheric:red_arid_sandstone", "atmospheric:red_arid_sandstone_slab",
            "atmospheric:ivory_travertine", "atmospheric:ivory_travertine_slab",
            "atmospheric:peach_travertine", "atmospheric:peach_travertine_slab",
            "atmospheric:persimmon_travertine", "atmospheric:persimmon_travertine_slab",
            "atmospheric:saffron_travertine", "atmospheric:saffron_travertine_slab",
            "aether:holystone", "aether:holystone_slab",
            "aether:mossy_holystone", "aether:mossy_holystone_slab",
            "aether:icestone", "aether:icestone_slab",
            "deep_aether:nimbus_stone", "deep_aether:nimbus_slab",
            "undergarden:depthrock", "undergarden:depthrock_slab",
            "undergarden:shiverstone", "undergarden:shiverstone_slab",
            "deeperdarker:sculk_stone", "deeperdarker:sculk_stone_slab",
            "deeperdarker:gloomslate", "deeperdarker:gloomslate_slab",
            "botania:livingrock", "botania:livingrock_slab",
            "ad_astra:moon_stone", "ad_astra:moon_stone_slab",
            "ad_astra:mars_stone", "ad_astra:mars_stone_slab",
            "ad_astra:venus_stone", "ad_astra:venus_stone_slab",
            "ad_astra:mercury_stone", "ad_astra:mercury_stone_slab",
            "ad_astra:glacio_stone", "ad_astra:glacio_stone_slab",
            "quark:jasper", "quark:jasper_slab",
            "quark:limestone", "quark:limestone_slab",
            "quark:shale", "quark:shale_slab",
            "quark:myalite", "quark:myalite_slab",
            "quark:permafrost", "quark:permafrost_slab",
            "quark:soul_sandstone", "quark:soul_sandstone_slab",
            "twigs:rhyolite", "twigs:rhyolite_slab",
            "twigs:schist", "twigs:schist_slab",
            "twigs:bloodstone", "twigs:bloodstone_slab"
    );

    /** Built-in sources that another mod already adds a slab for; when it is present, that slab is used instead of ours. */
    private static final Map<String, String> PREFER_EXISTING = Map.of(
            "minecraft:calcite", "twigs:calcite_slab",
            "minecraft:tuff", "twigs:tuff_slab"
    );

    private static final Map<String, String> SHORT_PREFIX = Map.of("biomesoplenty", "bop");

    private static final List<TerrainSlabBlock> REGISTERED = new ArrayList<>();
    private static final Map<Block, TerrainSlabBlock> BY_SOURCE = new HashMap<>();
    private static final Map<String, String> REUSE_ACTIVE = new LinkedHashMap<>(REUSE);
    private static final List<TerrainSlabBlock> REGISTERED_VIEW = Collections.unmodifiableList(REGISTERED);
    private static final Map<String, String> REUSE_VIEW = Collections.unmodifiableMap(REUSE_ACTIVE);

    private SlabSources() {
    }

    public static List<TerrainSlabBlock> registered() {
        return REGISTERED_VIEW;
    }

    /** TerraSlabs' slab for a full block, or null. */
    public static TerrainSlabBlock slabFor(Block source) {
        return BY_SOURCE.get(source);
    }

    /** Source id to existing slab id, for worldgen. */
    public static Map<String, String> reuse() {
        return REUSE_VIEW;
    }

    private static Map<String, String> ordered(String... keysAndValues) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put(keysAndValues[i], keysAndValues[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }

    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            List<SlabSource> sources = new ArrayList<>(BUILT_IN);
            sources.addAll(readExtraSources(LegacyConfigs.migratedConfigFile("extra_sources.json")));
            Map<String, SlabSource> seen = new LinkedHashMap<>();
            for (SlabSource source : sources) {
                seen.putIfAbsent(source.source().toString(), source);
            }
            List<SlabSource> missing = registerSlabs(seen.values(), helper);
            // Mods register their blocks one after another, and only the built-in ones are sure to come before TerraSlabs
            // (mods.toml). The rest get a second try after the last mod's blocks.
            IEventBus lastBus = missing.isEmpty() ? null : lastModBus();
            if (lastBus == null) {
                finishBlocks(missing);
            } else {
                lastBus.addListener(EventPriority.LOWEST, false, RegisterEvent.class, last -> last.register(ForgeRegistries.Keys.BLOCKS,
                        lastHelper -> finishBlocks(registerSlabs(missing, lastHelper))));
            }
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            for (TerrainSlabBlock slab : REGISTERED) {
                helper.register(ForgeRegistries.BLOCKS.getKey(slab), new TerrainSlabItem(slab, new Item.Properties()));
            }
        });
    }

    /** Registers a slab for every source whose block exists, and returns the sources of loaded mods whose block does not. */
    private static List<SlabSource> registerSlabs(Collection<SlabSource> sources, RegisterEvent.RegisterHelper<Block> helper) {
        List<SlabSource> missing = new ArrayList<>();
        for (SlabSource source : sources) {
            String modId = source.source().getNamespace();
            if (!modId.equals("minecraft") && !ModList.get().isLoaded(modId)) {
                continue;
            }
            Block sourceBlock = ForgeRegistries.BLOCKS.getValue(source.source());
            if (sourceBlock == null || !source.source().equals(ForgeRegistries.BLOCKS.getKey(sourceBlock))) {
                missing.add(source);
                continue;
            }
            if (sourceBlock.defaultDestroyTime() < 0) {
                // Unbreakable terrain (bedrock-like dimension walls) must not become a slab players can mine.
                LOGGER.warn("TerraSlabs: source block {} is unbreakable; no slab for it", source.source());
                continue;
            }
            String existing = PREFER_EXISTING.get(source.source().toString());
            if (existing != null && ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(existing))) {
                REUSE_ACTIVE.put(source.source().toString(), existing);
                continue;
            }
            TerrainSlabBlock slab = create(source, sourceBlock);
            helper.register(slabId(source.source()), slab);
            REGISTERED.add(slab);
            BY_SOURCE.put(sourceBlock, slab);
        }
        return missing;
    }

    /** Runs once, after the last slab is registered. */
    private static void finishBlocks(List<SlabSource> missing) {
        for (SlabSource source : missing) {
            LOGGER.warn("TerraSlabs: source block {} does not exist; no slab for it", source.source());
        }
        for (TerrainSlabBlock slab : REGISTERED) {
            slab.resolveLinks();
        }
        LOGGER.info("TerraSlabs: registered {} terrain slabs", REGISTERED.size());
    }

    /** The event bus of the last mod that registers after TerraSlabs, or null when none does. */
    @Nullable
    private static IEventBus lastModBus() {
        IEventBus[] last = new IEventBus[1];
        boolean[] after = new boolean[1];
        ModList.get().forEachModInOrder(mod -> {
            if (mod.getModId().equals(TerraSlabs.MOD_ID)) {
                after[0] = true;
            } else if (after[0] && mod instanceof FMLModContainer container) {
                last[0] = container.getEventBus();
            }
        });
        return last[0];
    }

    private static TerrainSlabBlock create(SlabSource source, Block sourceBlock) {
        BlockState sourceState = sourceBlock.defaultBlockState();
        // These can read properties only the source block has (redstone ore's lit), which fails on a slab state.
        int light = sourceState.getLightEmission();
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.copy(sourceBlock)
                .lightLevel(state -> light)
                .mapColor(sourceBlock.defaultMapColor())
                .emissiveRendering((state, level, pos) -> sourceState.emissiveRendering(level, pos))
                .hasPostProcess((state, level, pos) -> sourceState.hasPostProcess(level, pos));
        if (source.kind() == SlabSource.Kind.FARMLAND) {
            return new FarmlandSlabBlock(source, sourceBlock, properties.randomTicks());
        }
        if (source.cover()) {
            boolean snowy = sourceBlock.defaultBlockState().hasProperty(BlockStateProperties.SNOWY);
            return snowy ? new SnowyCoverSlabBlock(source, sourceBlock, properties.randomTicks())
                    : new CoverSlabBlock(source, sourceBlock, properties.randomTicks());
        }
        if (sourceBlock instanceof FallingBlock) {
            return new FallingTerrainSlabBlock(source, sourceBlock, properties);
        }
        return new TerrainSlabBlock(source, sourceBlock, properties);
    }

    static ResourceLocation slabId(ResourceLocation source) {
        String path = source.getPath().replace("_block", "");
        String modId = source.getNamespace();
        if (!modId.equals("minecraft")) {
            String prefix = SHORT_PREFIX.getOrDefault(modId, modId);
            if (!path.startsWith(prefix + "_")) {
                path = prefix + "_" + path;
            }
        }
        return new ResourceLocation(TerraSlabs.MOD_ID, path + "_slab");
    }

    /** What a new extra_sources.json contains: strict JSON, so explanations are values of keys that start with _. */
    private static final String EXTRA_SOURCES_TEMPLATE = """
            {
              "_comment": [
                "TerraSlabs: extra slab sources",
                "",
                "Every block listed under sources (at the bottom) gets its own terrain slab. The slab generates wherever that",
                "block forms a one-block step in the terrain, in any dimension. Use it for terrain blocks of mods TerraSlabs",
                "does not support out of the box.",
                "Full guide: https://github.com/SolarBiscuit/TerraSlabs/blob/main/.github/extra-sources.md",
                "",
                "KEYS OF AN ENTRY",
                "source:   Required. The id of the full block, modid:block_name. In game, press F3 and look at the block: its id",
                "          is on the right, under Targeted Block.",
                "tool:     shovel, pickaxe, axe or hoe: what mines the slab. Left out, it follows the block's sound.",
                "cover:    true for grass-like blocks, a top layer over another block. Needs partner.",
                "partner:  The block under the cover, such as dirt under grass. The cover turns into it when smothered.",
                "spreads:  true if the cover spreads onto its partner, as grass does onto dirt.",
                "tills_to: The block a hoe turns the slab into, such as minecraft:farmland. That block needs a slab too.",
                "",
                "GOOD TO KNOW",
                "- Put a comma after every entry except the last.",
                "- Keys that start with _ are ignored, so you can add a _comment of your own to any entry.",
                "- Restart the game after editing. The server and every player need the same entries.",
                "- In existing worlds, slabs only generate in new chunks.",
                "- Removing an entry removes its slabs from your worlds.",
                "- Entries for mods that are not installed are ignored.",
                "- If a slab is missing, search latest.log for TerraSlabs."
              ],
              "_example": [
                { "source": "examplemod:red_clay" },
                { "source": "examplemod:rich_dirt", "tool": "shovel", "tills_to": "minecraft:farmland" },
                { "source": "examplemod:rich_grass_block", "cover": true, "partner": "examplemod:rich_dirt", "spreads": true }
              ],
              "sources": [
              ]
            }
            """;
    /** Hash of the // comment file that 0.6.2 to 0.6.4 wrote, to replace it when nobody has edited it. */
    private static final int OLD_TEMPLATE_HASH = -1805841730;

    /**
     * config/SolConfig/terraslabs/extra_sources.json: an object whose "sources" list holds {"source": "mod:block"} objects, with
     * optional "cover": true, "partner": "mod:block", "spreads": true, "tool": "shovel|pickaxe|axe|hoe" and "tills_to":
     * "mod:block" (guide in .github/extra-sources.md). Also reads the bare list, with or without // comments, of 0.6.4 and older.
     * The order mods load in does not matter; entries whose block does not exist are skipped with a warning. Public for the
     * game tests.
     */
    public static List<SlabSource> readExtraSources(Path file) {
        List<SlabSource> result = new ArrayList<>();
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, EXTRA_SOURCES_TEMPLATE);
                return result;
            }
            String text = Files.readString(file);
            if (text.strip().equals("[]") || text.replace("\r\n", "\n").hashCode() == OLD_TEMPLATE_HASH) {
                // Untouched file of an older version: still no entries, now with the current explanation.
                Files.writeString(file, EXTRA_SOURCES_TEMPLATE);
                return result;
            }
            JsonElement root = JsonParser.parseString(text);
            if (root.isJsonObject() && !root.getAsJsonObject().has("sources")) {
                throw new JsonParseException("there is no \"sources\" list");
            }
            JsonArray array = root.isJsonObject() ? root.getAsJsonObject().getAsJsonArray("sources") : root.getAsJsonArray();
            for (JsonElement element : array) {
                JsonObject o = element.getAsJsonObject();
                if (o.size() > 0 && o.keySet().stream().allMatch(key -> key.startsWith("_"))) {
                    continue; // only a comment
                }
                ResourceLocation source = new ResourceLocation(o.get("source").getAsString());
                boolean cover = o.has("cover") && o.get("cover").getAsBoolean();
                ResourceLocation partner = o.has("partner") ? new ResourceLocation(o.get("partner").getAsString()) : null;
                boolean spreads = o.has("spreads") && o.get("spreads").getAsBoolean();
                SlabSource.Tool tool = o.has("tool") ? SlabSource.Tool.valueOf(o.get("tool").getAsString().toUpperCase(java.util.Locale.ROOT)) : null;
                ResourceLocation tillsTo = o.has("tills_to") ? new ResourceLocation(o.get("tills_to").getAsString()) : null;
                SlabSource.Kind kind = cover && partner != null ? SlabSource.Kind.COVER : SlabSource.Kind.PLAIN;
                result.add(new SlabSource(source, kind, partner, spreads, tool, tillsTo));
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.error("TerraSlabs: could not read {}", file, e);
        }
        return result;
    }

    static Item itemFor(Block block) {
        Item item = block.asItem();
        return item instanceof BlockItem ? item : null;
    }
}
