package com.solarbiscuit.terraslabs.world;

import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import com.solarbiscuit.terraslabs.slab.CoverSlabBlock;
import com.solarbiscuit.terraslabs.slab.SlabSources;
import com.solarbiscuit.terraslabs.slab.SnowyCoverSlabBlock;
import com.solarbiscuit.terraslabs.slab.TerrainSlabBlock;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable natural block -> slab lookup used by worldgen, together with the worldgen settings that shape its output
 * ({@link Settings}, disabled dimensions and biomes). Built once per server start ({@link #rebuild()}, on
 * ServerAboutToStartEvent) and published through a volatile field, so concurrent worldgen threads (C2ME) only ever read
 * one consistent snapshot: editing the config while the server runs cannot change generation half-way through a session.
 *
 * <p>The map never contains air (air "sources" are skipped), which TerrainSlabFeature relies on to reject air cells
 * before looking anything up.
 */
public final class TerrainSlabMap {
    /**
     * @param slab        the slab placed on top of the ground block
     * @param ground      what the ground block turns into under the slab (grass becomes dirt), or null to keep it
     * @param snowy       whether the slab has a snowy look to set in cold biomes
     * @param ceilingSlab the top slab hung under this block on ceilings, or null when it must not hang (grass-like
     *                    cover, falling sand and gravel, blocks that change the ground)
     */
    public record Entry(BlockState slab, @Nullable BlockState ground, boolean snowy, @Nullable BlockState ceilingSlab) {
    }

    /** The worldgen settings of one snapshot. */
    public record Settings(boolean surface, boolean cornerFill, double slabChance, boolean snowySlabs, boolean vegetationOnSlabs,
                           boolean caveFloors, boolean caveCeilings, int caveMinY, int caveMaxY, double caveChance,
                           boolean ceilingDimensionFloors, boolean ceilingDimensionCeilings) {
        /** Generation as in 0.5.x and before: surface (open sky) and floors (ceiling dimensions) only. */
        public static Settings legacy(boolean cornerFill) {
            return new Settings(true, cornerFill, 1.0, true, true, false, false, Integer.MIN_VALUE, Integer.MAX_VALUE, 1.0, true, false);
        }

        /** Copy with only cave generation (open-sky dimensions) on: no surface pass. */
        public Settings cavesOnly(boolean floors, boolean ceilings) {
            return new Settings(false, cornerFill, slabChance, snowySlabs, vegetationOnSlabs, floors, ceilings, caveMinY, caveMaxY, caveChance,
                    ceilingDimensionFloors, ceilingDimensionCeilings);
        }

        /** Copy with ceilings on in ceiling dimensions as well (floors unchanged). */
        public Settings withCeilingDimensionCeilings(boolean ceilings) {
            return new Settings(surface, cornerFill, slabChance, snowySlabs, vegetationOnSlabs, caveFloors, caveCeilings, caveMinY, caveMaxY,
                    caveChance, ceilingDimensionFloors, ceilings);
        }

        static Settings fromConfig() {
            return new Settings(
                    TerraSlabsConfig.getOr(TerraSlabsConfig.SURFACE_ENABLED::get, true),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CORNER_FILL::get, true),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.SLAB_CHANCE::get, 1.0),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.SNOWY_SLABS::get, true),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.VEGETATION_ON_SLABS::get, true),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CAVE_FLOORS::get, true),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CAVE_CEILINGS::get, false),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CAVE_MIN_Y::get, -64),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CAVE_MAX_Y::get, 320),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CAVE_CHANCE::get, 1.0),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CEILING_DIM_FLOORS::get, true),
                    TerraSlabsConfig.getOr(TerraSlabsConfig.CEILING_DIM_CEILINGS::get, false));
        }
    }

    /** Biomes that get no slabs in one dimension: ids and tags (from worldgen.disabledBiomes). */
    public record BiomeFilter(Set<ResourceLocation> biomes, List<TagKey<Biome>> tags) {
        public boolean excludes(Holder<Biome> biome) {
            if (!biomes.isEmpty() && biome.unwrapKey().map(key -> biomes.contains(key.location())).orElse(false)) {
                return true;
            }
            for (TagKey<Biome> tag : tags) {
                if (biome.is(tag)) {
                    return true;
                }
            }
            return false;
        }

        boolean isEmpty() {
            return biomes.isEmpty() && tags.isEmpty();
        }

        BiomeFilter merge(BiomeFilter other) {
            Set<ResourceLocation> b = new HashSet<>(biomes);
            b.addAll(other.biomes);
            List<TagKey<Biome>> t = new ArrayList<>(tags);
            t.addAll(other.tags);
            return new BiomeFilter(Set.copyOf(b), List.copyOf(t));
        }
    }

    /**
     * worldgen.disabledBiomes, parsed: entries for every dimension, and per dimension with its own entries the merge of
     * both. Entries are "biome", "#tag", "dimension|biome" or "dimension|#tag"; malformed ones are skipped.
     */
    public record BiomeFilters(BiomeFilter all, Map<ResourceLocation, BiomeFilter> perDimension) {
        public static BiomeFilters parse(List<? extends String> entries) {
            Set<ResourceLocation> allBiomes = new HashSet<>();
            List<TagKey<Biome>> allTags = new ArrayList<>();
            Map<ResourceLocation, Set<ResourceLocation>> dimBiomes = new HashMap<>();
            Map<ResourceLocation, List<TagKey<Biome>>> dimTags = new HashMap<>();
            for (String entry : entries) {
                int bar = entry.indexOf('|');
                ResourceLocation dimension = bar < 0 ? null : ResourceLocation.tryParse(entry.substring(0, bar).trim());
                String biome = (bar < 0 ? entry : entry.substring(bar + 1)).trim();
                boolean tag = biome.startsWith("#");
                ResourceLocation id = ResourceLocation.tryParse(tag ? biome.substring(1) : biome);
                if (id == null || (bar >= 0 && dimension == null)) {
                    continue;
                }
                if (tag) {
                    TagKey<Biome> key = TagKey.create(Registries.BIOME, id);
                    (dimension == null ? allTags : dimTags.computeIfAbsent(dimension, d -> new ArrayList<>())).add(key);
                } else {
                    (dimension == null ? allBiomes : dimBiomes.computeIfAbsent(dimension, d -> new HashSet<>())).add(id);
                }
            }
            BiomeFilter all = new BiomeFilter(Set.copyOf(allBiomes), List.copyOf(allTags));
            Map<ResourceLocation, BiomeFilter> perDimension = new HashMap<>();
            Set<ResourceLocation> dimensions = new HashSet<>(dimBiomes.keySet());
            dimensions.addAll(dimTags.keySet());
            for (ResourceLocation dimension : dimensions) {
                perDimension.put(dimension, all.merge(new BiomeFilter(Set.copyOf(dimBiomes.getOrDefault(dimension, Set.of())),
                        List.copyOf(dimTags.getOrDefault(dimension, List.of())))));
            }
            return new BiomeFilters(all, Map.copyOf(perDimension));
        }

        /** The biomes of a dimension that get no slabs, or null when there are none. */
        @Nullable
        public BiomeFilter forDimension(ResourceLocation dimension) {
            BiomeFilter filter = perDimension.getOrDefault(dimension, all);
            return filter.isEmpty() ? null : filter;
        }
    }

    private static final Object LOCK = new Object();
    private static volatile TerrainSlabMap current;

    private final Map<Block, Entry> entries;
    private final Settings settings;
    private final Set<ResourceLocation> disabledDimensions;
    private final BiomeFilters biomes;

    private TerrainSlabMap(Map<Block, Entry> entries, Settings settings, Set<ResourceLocation> disabledDimensions, BiomeFilters biomes) {
        this.entries = entries;
        this.settings = settings;
        this.disabledDimensions = disabledDimensions;
        this.biomes = biomes;
    }

    /** The current snapshot. Built on first use if no server has started yet (double-checked, so built once). */
    public static TerrainSlabMap get() {
        TerrainSlabMap map = current;
        if (map == null) {
            synchronized (LOCK) {
                map = current;
                if (map == null) {
                    map = build();
                    current = map;
                }
            }
        }
        return map;
    }

    /** Takes the same lock as {@link #get()}, so a late lazy build can never overwrite a newer snapshot. */
    public static void rebuild() {
        synchronized (LOCK) {
            current = build();
        }
    }

    public Settings settings() {
        return settings;
    }

    /** Whether inside corners that only touch a step diagonally also get a slab (config, read at snapshot time). */
    public boolean cornerFill() {
        return settings.cornerFill();
    }

    /** Whether the dimension is listed in worldgen.disabledDimensions (config, read at snapshot time). */
    public boolean dimensionDisabled(ResourceLocation dimension) {
        return disabledDimensions.contains(dimension);
    }

    /** The biomes of this dimension that get no slabs, or null when there are none (the common case: no lookups). */
    @Nullable
    public BiomeFilter biomeFilter(ResourceLocation dimension) {
        return biomes.forDimension(dimension);
    }

    @Nullable
    public Entry get(Block ground) {
        return entries.get(ground);
    }

    public boolean isTerrain(BlockState state) {
        return entries.containsKey(state.getBlock());
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    @Nullable
    private static BlockState ceilingSlab(BlockState slab, @Nullable BlockState ground, boolean cover) {
        if (cover || ground != null || slab.getBlock() instanceof Fallable || !slab.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            return null;
        }
        return slab.setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
    }

    private static TerrainSlabMap build() {
        Set<String> disabled = new HashSet<>(TerraSlabsConfig.getOr(TerraSlabsConfig.DISABLED_SOURCES::get, List.of()));
        Map<Block, Entry> entries = new IdentityHashMap<>();
        for (TerrainSlabBlock slab : SlabSources.registered()) {
            if (slab.sourceBlock().defaultBlockState().isAir()
                    || disabled.contains(ForgeRegistries.BLOCKS.getKey(slab.sourceBlock()).toString())) {
                continue;
            }
            BlockState ground = null;
            if (slab instanceof CoverSlabBlock && slab.source().partner() != null) {
                Block partner = ForgeRegistries.BLOCKS.getValue(slab.source().partner());
                if (partner != null) {
                    ground = partner.defaultBlockState();
                }
            }
            boolean cover = slab instanceof CoverSlabBlock;
            entries.put(slab.sourceBlock(), new Entry(slab.defaultBlockState(), ground, slab instanceof SnowyCoverSlabBlock,
                    ceilingSlab(slab.defaultBlockState(), ground, cover)));
        }
        for (Map.Entry<String, String> reuse : SlabSources.reuse().entrySet()) {
            if (disabled.contains(reuse.getKey())) {
                continue;
            }
            ResourceLocation sourceId = new ResourceLocation(reuse.getKey());
            ResourceLocation slabId = new ResourceLocation(reuse.getValue());
            if (!ForgeRegistries.BLOCKS.containsKey(sourceId) || !ForgeRegistries.BLOCKS.containsKey(slabId)) {
                continue;
            }
            BlockState slab = ForgeRegistries.BLOCKS.getValue(slabId).defaultBlockState();
            Block source = ForgeRegistries.BLOCKS.getValue(sourceId);
            if (slab.hasProperty(BlockStateProperties.SLAB_TYPE) && !source.defaultBlockState().isAir()) {
                entries.putIfAbsent(source, new Entry(slab, null, false, ceilingSlab(slab, null, false)));
            }
        }
        Set<ResourceLocation> disabledDimensions = new HashSet<>();
        for (String id : TerraSlabsConfig.getOr(TerraSlabsConfig.DISABLED_DIMENSIONS::get, List.<String>of())) {
            ResourceLocation dimension = ResourceLocation.tryParse(id);
            if (dimension != null) {
                disabledDimensions.add(dimension);
            }
        }
        BiomeFilters biomes = BiomeFilters.parse(TerraSlabsConfig.getOr(TerraSlabsConfig.DISABLED_BIOMES::get, List.<String>of()));
        return new TerrainSlabMap(entries, Settings.fromConfig(), Set.copyOf(disabledDimensions), biomes);
    }
}
