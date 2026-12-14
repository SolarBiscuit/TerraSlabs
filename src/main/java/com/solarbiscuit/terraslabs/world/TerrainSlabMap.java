package com.solarbiscuit.terraslabs.world;

import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import com.solarbiscuit.terraslabs.slab.CoverSlabBlock;
import com.solarbiscuit.terraslabs.slab.SlabSources;
import com.solarbiscuit.terraslabs.slab.SnowyCoverSlabBlock;
import com.solarbiscuit.terraslabs.slab.TerrainSlabBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable natural block -> slab lookup used by worldgen, together with the worldgen settings that shape its output
 * (corner fill, disabled dimensions). Built once per server start ({@link #rebuild()}, on ServerAboutToStartEvent) and published through a
 * volatile field, so concurrent worldgen threads (C2ME) only ever read one consistent snapshot: editing the config
 * while the server runs cannot change generation half-way through a session.
 *
 * <p>The map never contains air (air "sources" are skipped), which TerrainSlabFeature relies on to reject air cells
 * before looking anything up.
 */
public final class TerrainSlabMap {
    /**
     * @param slab   the slab placed on top of the ground block
     * @param ground what the ground block turns into under the slab (grass becomes dirt), or null to keep it
     * @param snowy  whether the slab has a snowy look to set in cold biomes
     */
    public record Entry(BlockState slab, @Nullable BlockState ground, boolean snowy) {
    }

    private static final Object LOCK = new Object();
    private static volatile TerrainSlabMap current;

    private final Map<Block, Entry> entries;
    private final boolean cornerFill;
    private final Set<ResourceLocation> disabledDimensions;

    private TerrainSlabMap(Map<Block, Entry> entries, boolean cornerFill, Set<ResourceLocation> disabledDimensions) {
        this.entries = entries;
        this.cornerFill = cornerFill;
        this.disabledDimensions = disabledDimensions;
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

    /** Whether inside corners that only touch a step diagonally also get a slab (config, read at snapshot time). */
    public boolean cornerFill() {
        return cornerFill;
    }

    /** Whether the dimension is listed in worldgen.disabledDimensions (config, read at snapshot time). */
    public boolean dimensionDisabled(ResourceLocation dimension) {
        return disabledDimensions.contains(dimension);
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
            entries.put(slab.sourceBlock(), new Entry(slab.defaultBlockState(), ground, slab instanceof SnowyCoverSlabBlock));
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
                entries.putIfAbsent(source, new Entry(slab, null, false));
            }
        }
        Set<ResourceLocation> disabledDimensions = new HashSet<>();
        for (String id : TerraSlabsConfig.getOr(TerraSlabsConfig.DISABLED_DIMENSIONS::get, List.<String>of())) {
            ResourceLocation dimension = ResourceLocation.tryParse(id);
            if (dimension != null) {
                disabledDimensions.add(dimension);
            }
        }
        return new TerrainSlabMap(entries, TerraSlabsConfig.getOr(TerraSlabsConfig.CORNER_FILL::get, true), Set.copyOf(disabledDimensions));
    }
}
