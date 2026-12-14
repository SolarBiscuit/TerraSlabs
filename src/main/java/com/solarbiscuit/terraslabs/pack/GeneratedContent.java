package com.solarbiscuit.terraslabs.pack;

import com.google.common.base.Suppliers;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.slab.SlabSource;
import com.solarbiscuit.terraslabs.slab.SlabSources;
import com.solarbiscuit.terraslabs.slab.TerrainSlabBlock;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SoundType;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Builds the generated pack's files from the slabs that were actually registered (so absent mods add nothing). The
 * files depend only on frozen registries and the loaded mod list, so each pack type's files are built once, on first
 * use, and shared by every later reload and world join (before, each open regenerated everything and re-read the
 * patched mods' jars). File contents are built in a fixed order, so they are byte-identical from launch to launch.
 */
public final class GeneratedContent {
    private static final Supplier<GeneratedPack.Contents> CLIENT = Suppliers.memoize(() -> GeneratedPack.Contents.of(clientFiles()));
    private static final Supplier<GeneratedPack.Contents> SERVER = Suppliers.memoize(() -> GeneratedPack.Contents.of(serverFiles()));

    private static final Set<SoundType> SHOVEL_SOUNDS = Set.of(SoundType.GRAVEL, SoundType.SAND, SoundType.GRASS, SoundType.ROOTED_DIRT,
            SoundType.MUD, SoundType.SOUL_SAND, SoundType.SOUL_SOIL, SoundType.SNOW, SoundType.POWDER_SNOW, SoundType.WET_GRASS,
            SoundType.SUSPICIOUS_SAND, SoundType.SUSPICIOUS_GRAVEL);
    private static final Set<SoundType> HOE_SOUNDS = Set.of(SoundType.MOSS, SoundType.MOSS_CARPET, SoundType.WART_BLOCK, SoundType.NETHER_WART,
            SoundType.SCULK);
    private static final Set<SoundType> AXE_SOUNDS = Set.of(SoundType.WOOD, SoundType.NETHER_WOOD, SoundType.BAMBOO_WOOD, SoundType.CHERRY_WOOD);

    private GeneratedContent() {
    }

    public static void addPackFinders(AddPackFindersEvent event) {
        PackType type = event.getPackType();
        Supplier<GeneratedPack.Contents> contents = contents(type);
        Pack.ResourcesSupplier supplier = id -> new GeneratedPack(type, contents);
        Pack.Info info = Pack.readPackInfo(GeneratedPack.ID, supplier);
        if (info == null) {
            return;
        }
        Pack pack = Pack.create(GeneratedPack.ID, Component.literal("TerraSlabs generated slabs"), true, supplier, info, type,
                Pack.Position.TOP, false, PackSource.BUILT_IN);
        event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    static Supplier<GeneratedPack.Contents> contents(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? CLIENT : SERVER;
    }

    /** SHA-256 over every generated file of one pack type, in sorted id order (dev check that output is stable). */
    public static String contentDigest(PackType type) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            Map<ResourceLocation, byte[]> sorted = new TreeMap<>(contents(type).get().files());
            for (Map.Entry<ResourceLocation, byte[]> file : sorted.entrySet()) {
                digest.update(file.getKey().toString().getBytes(StandardCharsets.UTF_8));
                digest.update(file.getValue());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static SlabSource.Tool toolFor(TerrainSlabBlock slab) {
        if (slab.source().tool() != null) {
            return slab.source().tool();
        }
        SoundType sound = slab.sourceBlock().defaultBlockState().getSoundType();
        if (SHOVEL_SOUNDS.contains(sound)) {
            return SlabSource.Tool.SHOVEL;
        }
        if (HOE_SOUNDS.contains(sound)) {
            return SlabSource.Tool.HOE;
        }
        if (AXE_SOUNDS.contains(sound)) {
            return SlabSource.Tool.AXE;
        }
        return SlabSource.Tool.PICKAXE;
    }

    private static Map<ResourceLocation, byte[]> clientFiles() {
        Map<ResourceLocation, byte[]> files = new HashMap<>();
        String blockstate = "{\"variants\":{\"\":{\"model\":\"terraslabs:block/derived_slab\"}}}";
        String itemModel = "{\"parent\":\"terraslabs:block/derived_slab\"}";
        for (TerrainSlabBlock slab : SlabSources.registered()) {
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(slab);
            put(files, id.getNamespace(), "blockstates/" + id.getPath() + ".json", blockstate);
            put(files, id.getNamespace(), "models/item/" + id.getPath() + ".json", itemModel);
        }
        return files;
    }

    private static Map<ResourceLocation, byte[]> serverFiles() {
        Map<ResourceLocation, byte[]> files = new HashMap<>();
        Map<SlabSource.Tool, JsonArray> mineable = new EnumMap<>(SlabSource.Tool.class);
        JsonArray all = new JsonArray();
        for (TerrainSlabBlock slab : SlabSources.registered()) {
            String id = ForgeRegistries.BLOCKS.getKey(slab).toString();
            all.add(id);
            mineable.computeIfAbsent(toolFor(slab), t -> new JsonArray()).add(id);

            // Farmland slabs only come from hoeing (farmland itself is creative-only), like farmland.
            Item sourceItem = slab.sourceBlock().asItem();
            if (sourceItem == Items.AIR || slab.source().kind() == SlabSource.Kind.FARMLAND) {
                continue;
            }
            // Vanilla ratios: 3 blocks -> 6 slabs, and 1 block -> 2 slabs in a stonecutter for stone-like blocks. Back
            // to blocks, 2 slabs -> 1 block: Quark's Slabs To Blocks already adds that for every 3 -> 6 slab recipe.
            String sourceId = ForgeRegistries.ITEMS.getKey(sourceItem).toString();
            String path = ForgeRegistries.BLOCKS.getKey(slab).getPath();
            put(files, TerraSlabs.MOD_ID, "recipes/" + path + ".json", craftingRecipe(sourceId, id));
            if (toolFor(slab) == SlabSource.Tool.PICKAXE) {
                put(files, TerraSlabs.MOD_ID, "recipes/" + path + "_from_stonecutting.json", stonecuttingRecipe(sourceId, id));
            }
            if (!ModList.get().isLoaded("quark")) {
                put(files, TerraSlabs.MOD_ID, "recipes/" + path + "_to_block.json", slabToBlockRecipe(id, sourceId));
            }
        }
        for (Map.Entry<SlabSource.Tool, JsonArray> entry : mineable.entrySet()) {
            put(files, "minecraft", "tags/blocks/mineable/" + entry.getKey().name().toLowerCase(java.util.Locale.ROOT) + ".json", tag(entry.getValue()));
        }
        put(files, "minecraft", "tags/blocks/slabs.json", tag(all));
        put(files, "minecraft", "tags/items/slabs.json", tag(all));
        put(files, TerraSlabs.MOD_ID, "tags/blocks/terrain_slabs.json", tag(all));
        put(files, TerraSlabs.MOD_ID, "tags/items/terrain_slabs.json", tag(all));

        JsonArray surfaces = all.deepCopy();
        for (String reused : SlabSources.reuse().values()) {
            if (ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(reused))) {
                surfaces.add(reused);
            }
        }
        put(files, TerraSlabs.MOD_ID, "tags/blocks/decoration_surfaces.json", tag(surfaces));

        unifyVinery(files);
        FeaturePatcher.patch(files);
        return files;
    }

    /** Let's Do Vinery adds its own grass, dirt and coarse dirt slabs: craft TerraSlabs' instead, and convert theirs 1:1. */
    private static void unifyVinery(Map<ResourceLocation, byte[]> files) {
        if (!ModList.get().isLoaded("vinery")) {
            return;
        }
        String disabled = "{\"conditions\":[{\"type\":\"forge:false\"}],\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[],\"result\":{\"item\":\"minecraft:air\"}}";
        for (String[] pair : new String[][]{{"grass_slab", "terraslabs:grass_slab"}, {"dirt_slab", "terraslabs:dirt_slab"}, {"coarse_dirt_slab", "terraslabs:coarse_dirt_slab"}}) {
            if (!ForgeRegistries.ITEMS.containsKey(new ResourceLocation(pair[1]))) {
                continue;
            }
            put(files, "vinery", "recipes/" + pair[0] + ".json", disabled);
            JsonObject ingredient = new JsonObject();
            ingredient.addProperty("item", "vinery:" + pair[0]);
            JsonArray ingredients = new JsonArray();
            ingredients.add(ingredient);
            JsonObject result = new JsonObject();
            result.addProperty("item", pair[1]);
            JsonObject recipe = new JsonObject();
            recipe.addProperty("type", "minecraft:crafting_shapeless");
            recipe.addProperty("category", "building");
            recipe.add("ingredients", ingredients);
            recipe.add("result", result);
            put(files, TerraSlabs.MOD_ID, "recipes/vinery_" + pair[0] + "_conversion.json", recipe.toString());
        }
    }

    private static String tag(JsonArray values) {
        JsonObject o = new JsonObject();
        o.addProperty("replace", false);
        o.add("values", values);
        return o.toString();
    }

    private static String craftingRecipe(String source, String result) {
        JsonObject key = new JsonObject();
        JsonObject item = new JsonObject();
        item.addProperty("item", source);
        key.add("#", item);
        JsonObject out = new JsonObject();
        out.addProperty("item", result);
        out.addProperty("count", 6);
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:crafting_shaped");
        o.addProperty("category", "building");
        JsonArray pattern = new JsonArray();
        pattern.add("###");
        o.add("pattern", pattern);
        o.add("key", key);
        o.add("result", out);
        return o.toString();
    }

    /** Two slabs stacked in a column make the block back, the shape Quark uses. */
    private static String slabToBlockRecipe(String slab, String result) {
        JsonObject key = new JsonObject();
        JsonObject item = new JsonObject();
        item.addProperty("item", slab);
        key.add("#", item);
        JsonObject out = new JsonObject();
        out.addProperty("item", result);
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:crafting_shaped");
        o.addProperty("category", "building");
        JsonArray pattern = new JsonArray();
        pattern.add("#");
        pattern.add("#");
        o.add("pattern", pattern);
        o.add("key", key);
        o.add("result", out);
        return o.toString();
    }

    private static String stonecuttingRecipe(String source, String result) {
        JsonObject ingredient = new JsonObject();
        ingredient.addProperty("item", source);
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:stonecutting");
        o.add("ingredient", ingredient);
        o.addProperty("result", result);
        o.addProperty("count", 2);
        return o.toString();
    }

    static void put(Map<ResourceLocation, byte[]> files, String namespace, String path, String content) {
        files.put(new ResourceLocation(namespace, path), content.getBytes(StandardCharsets.UTF_8));
    }
}
