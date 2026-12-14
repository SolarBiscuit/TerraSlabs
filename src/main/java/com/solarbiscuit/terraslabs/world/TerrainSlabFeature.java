package com.solarbiscuit.terraslabs.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.function.Predicate;

/**
 * Places a slab at the foot of every one-block step of natural terrain, once per chunk. It runs before vegetation,
 * so plants and the snow layer are placed afterwards on top of (or around) the slabs.
 *
 * <p>Open-sky dimensions read only heightmaps for the 18x18 area and then a handful of blocks for each candidate.
 * Dimensions with a ceiling (Nether, Undergarden) scan the center chunk's sections, skipping any section whose palette
 * has no terrain block. Only the center chunk is written; neighbours are only read.
 *
 * <p>Determinism: for a given center chunk and given neighbour contents the output is fixed (cells are visited in a
 * fixed order and the settings come from the {@link TerrainSlabMap} snapshot). Optimisations must keep it
 * byte-identical; TerraSlabsWorldgenGameTests checks that against hashes recorded from 0.2.5. One order dependence is
 * inherited and kept on purpose: neighbour chunks are read as they are, so on a chunk seam the result can depend on
 * whether the neighbour has already been decorated (its plants, snow layer or slabs change its heights). Vanilla
 * features that cross chunk borders behave the same way.
 */
public class TerrainSlabFeature extends Feature<NoneFeatureConfiguration> {
    private static final int W = 18;

    public TerrainSlabFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        TerrainSlabMap map = TerrainSlabMap.get();
        if (map.isEmpty()) {
            return false;
        }
        WorldGenLevel level = context.level();
        if (map.dimensionDisabled(level.getLevel().dimension().location())) {
            return false;
        }
        ChunkPos chunkPos = new ChunkPos(context.origin());
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        boolean cornerFill = map.cornerFill();
        return level.dimensionType().hasCeiling()
                ? placeOnFloors(level, chunk, chunkPos, map, cornerFill)
                : placeOnSurface(level, chunk, chunkPos, map, cornerFill);
    }

    /** Dev hook for the golden worldgen game test: runs the feature on one chunk with an explicit corner-fill setting. */
    public static boolean placeForTest(WorldGenLevel level, ChunkPos chunkPos, boolean cornerFill) {
        TerrainSlabMap map = TerrainSlabMap.get();
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        return level.dimensionType().hasCeiling()
                ? placeOnFloors(level, chunk, chunkPos, map, cornerFill)
                : placeOnSurface(level, chunk, chunkPos, map, cornerFill);
    }

    private static boolean placeOnSurface(WorldGenLevel level, ChunkAccess chunk, ChunkPos chunkPos, TerrainSlabMap map, boolean cornerFill) {
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        // First air block above the surface, for the chunk plus a one-block border.
        int[] heights = new int[W * W];
        for (int dz = -1; dz <= 16; dz++) {
            for (int dx = -1; dx <= 16; dx++) {
                boolean inside = dx >= 0 && dx < 16 && dz >= 0 && dz < 16;
                heights[(dz + 1) * W + dx + 1] = inside
                        ? chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, dx, dz) + 1
                        : level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, minX + dx, minZ + dz);
            }
        }
        int minY = level.getMinBuildHeight() + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int i = (dz + 1) * W + dx + 1;
                int top = heights[i];
                if (top <= minY) {
                    continue;
                }
                int step = top + 1;
                int n = heights[i - W], s = heights[i + W], w = heights[i - 1], e = heights[i + 1];
                if (n > top && s > top && w > top && e > top) {
                    continue; // a pit, not an edge
                }
                int x = minX + dx;
                int z = minZ + dz;
                boolean hasStep = (n == step && isTerrain(level, chunk, map, probe.set(x, top, z - 1)))
                        || (s == step && isTerrain(level, chunk, map, probe.set(x, top, z + 1)))
                        || (w == step && isTerrain(level, chunk, map, probe.set(x - 1, top, z)))
                        || (e == step && isTerrain(level, chunk, map, probe.set(x + 1, top, z)));
                if (!hasStep && cornerFill && n <= top && s <= top && w <= top && e <= top) {
                    hasStep = (heights[i - W - 1] == step && isTerrain(level, chunk, map, probe.set(x - 1, top, z - 1)))
                            || (heights[i - W + 1] == step && isTerrain(level, chunk, map, probe.set(x + 1, top, z - 1)))
                            || (heights[i + W - 1] == step && isTerrain(level, chunk, map, probe.set(x - 1, top, z + 1)))
                            || (heights[i + W + 1] == step && isTerrain(level, chunk, map, probe.set(x + 1, top, z + 1)));
                }
                if (!hasStep) {
                    continue;
                }
                TerrainSlabMap.Entry entry = map.get(chunk.getBlockState(pos.set(x, top - 1, z)).getBlock());
                if (entry != null) {
                    place(level, entry, pos.set(x, top, z));
                    placed = true;
                }
            }
        }
        return placed;
    }

    private static boolean placeOnFloors(WorldGenLevel level, ChunkAccess chunk, ChunkPos chunkPos, TerrainSlabMap map, boolean cornerFill) {
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int bottom = level.getMinBuildHeight() + 1;
        int ceiling = level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 3;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        LevelChunkSection[] sections = chunk.getSections();
        Predicate<BlockState> terrain = map::isTerrain;
        boolean placed = false;
        for (int si = 0; si < sections.length; si++) {
            LevelChunkSection section = sections[si];
            int sectionY = chunk.getSectionYFromSectionIndex(si) << 4;
            if (section.hasOnlyAir() || sectionY + 15 < bottom || sectionY > ceiling
                    || !section.getStates().maybeHas(terrain)) {
                continue;
            }
            for (int ly = 0; ly < 16; ly++) {
                int y = sectionY + ly;
                if (y < bottom || y > ceiling) {
                    continue;
                }
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        // Same test as "terrain block with two air blocks above", cheapest rejection first: most cells
                        // are air or buried terrain. All reads are side-effect free, so the order does not change the
                        // result, and reads go through the live section so earlier placements stay visible.
                        BlockState state = section.getBlockState(lx, ly, lz);
                        if (state.isAir()) {
                            continue; // the map never contains air
                        }
                        int x = minX + lx;
                        int z = minZ + lz;
                        int top = y + 1;
                        if (!column(chunk, section, pos, x, z, lx, lz, sectionY, ly + 1).isAir()
                                || !column(chunk, section, pos, x, z, lx, lz, sectionY, ly + 2).isAir()) {
                            continue;
                        }
                        TerrainSlabMap.Entry entry = map.get(state.getBlock());
                        if (entry == null) {
                            continue;
                        }
                        if (floorEdge(level, chunk, map, probe, x, top, z, cornerFill)) {
                            place(level, entry, pos.set(x, top, z));
                            placed = true;
                        }
                    }
                }
            }
        }
        return placed;
    }

    /** The block at (x, sectionY + ly, z) in this chunk, read from the section directly while still inside it. */
    private static BlockState column(ChunkAccess chunk, LevelChunkSection section, BlockPos.MutableBlockPos pos, int x, int z, int lx, int lz,
                                     int sectionY, int ly) {
        return ly < 16 ? section.getBlockState(lx, ly, lz) : chunk.getBlockState(pos.set(x, sectionY + ly, z));
    }

    /** One cardinal neighbour is a one-block terrain step up, and at least one is open at this height. */
    private static boolean floorEdge(WorldGenLevel level, ChunkAccess chunk, TerrainSlabMap map, BlockPos.MutableBlockPos probe,
                                     int x, int top, int z, boolean cornerFill) {
        boolean open = false;
        boolean step = false;
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 2 ? -1 : d == 3 ? 1 : 0);
            int nz = z + (d == 0 ? -1 : d == 1 ? 1 : 0);
            BlockState side = read(level, chunk, probe.set(nx, top, nz));
            if (side.isAir()) {
                open = true;
            } else if (!step && map.isTerrain(side) && read(level, chunk, probe.set(nx, top + 1, nz)).isAir()) {
                step = true;
            }
        }
        if (!open) {
            return false;
        }
        if (!step && cornerFill) {
            for (int d = 0; d < 4 && !step; d++) {
                int nx = x + ((d & 1) == 0 ? -1 : 1);
                int nz = z + ((d & 2) == 0 ? -1 : 1);
                step = map.isTerrain(read(level, chunk, probe.set(nx, top, nz))) && read(level, chunk, probe.set(nx, top + 1, nz)).isAir();
            }
        }
        return step;
    }

    private static boolean isTerrain(WorldGenLevel level, ChunkAccess chunk, TerrainSlabMap map, BlockPos.MutableBlockPos pos) {
        return map.isTerrain(read(level, chunk, pos));
    }

    private static BlockState read(WorldGenLevel level, ChunkAccess chunk, BlockPos pos) {
        ChunkPos c = chunk.getPos();
        return (pos.getX() >> 4) == c.x && (pos.getZ() >> 4) == c.z ? chunk.getBlockState(pos) : level.getBlockState(pos);
    }

    private static void place(WorldGenLevel level, TerrainSlabMap.Entry entry, BlockPos pos) {
        BlockState slab = entry.slab();
        if (entry.snowy() && level.getBiome(pos).value().coldEnoughToSnow(pos)) {
            slab = slab.setValue(BlockStateProperties.SNOWY, true);
        }
        level.setBlock(pos, slab, 2);
        if (entry.ground() != null) {
            level.setBlock(pos.below(), entry.ground(), 2);
        }
    }
}
