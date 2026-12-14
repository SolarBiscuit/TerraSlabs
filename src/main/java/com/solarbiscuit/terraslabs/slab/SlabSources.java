package com.solarbiscuit.terraslabs.slab;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
            sources.addAll(readExtraSources());
            Map<String, SlabSource> seen = new LinkedHashMap<>();
            for (SlabSource source : sources) {
                seen.putIfAbsent(source.source().toString(), source);
            }
            for (SlabSource source : seen.values()) {
                String modId = source.source().getNamespace();
                if (!modId.equals("minecraft") && !ModList.get().isLoaded(modId)) {
                    continue;
                }
                Block sourceBlock = ForgeRegistries.BLOCKS.getValue(source.source());
                if (sourceBlock == null || !source.source().equals(ForgeRegistries.BLOCKS.getKey(sourceBlock))) {
                    LOGGER.warn("TerraSlabs: source block {} is not registered (yet); no slab for it", source.source());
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
                ResourceLocation id = slabId(source.source());
                TerrainSlabBlock slab = create(source, sourceBlock);
                helper.register(id, slab);
                REGISTERED.add(slab);
                BY_SOURCE.put(sourceBlock, slab);
            }
            for (TerrainSlabBlock slab : REGISTERED) {
                slab.resolveLinks();
            }
            LOGGER.info("TerraSlabs: registered {} terrain slabs", REGISTERED.size());
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            for (TerrainSlabBlock slab : REGISTERED) {
                helper.register(ForgeRegistries.BLOCKS.getKey(slab), new TerrainSlabItem(slab, new Item.Properties()));
            }
        });
    }

    private static TerrainSlabBlock create(SlabSource source, Block sourceBlock) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.copy(sourceBlock);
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

    /**
     * config/terraslabs/extra_sources.json: a list of {"source": "mod:block"} objects, with optional "cover": true,
     * "partner": "mod:block", "spreads": true, "tool": "shovel|pickaxe|axe|hoe" and "tills_to": "mod:block". The source's mod must load before
     * TerraSlabs registers its blocks; entries whose block does not exist yet are skipped with a warning.
     */
    private static List<SlabSource> readExtraSources() {
        Path file = LegacyConfigs.migratedConfigFile("extra_sources.json");
        List<SlabSource> result = new ArrayList<>();
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, "[]\n");
                return result;
            }
            JsonArray array;
            try (Reader reader = Files.newBufferedReader(file)) {
                array = JsonParser.parseReader(reader).getAsJsonArray();
            }
            for (JsonElement element : array) {
                JsonObject o = element.getAsJsonObject();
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
