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
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Places a slab at the foot of every one-block step of natural terrain, once per chunk. It runs before vegetation,
 * so plants and the snow layer are placed afterwards on top of (or around) the slabs.
 *
 * <p>Open-sky dimensions read only heightmaps for the 18x18 area and then a handful of blocks for each candidate on the
 * surface. Their caves (worldgen.caves) and dimensions with a ceiling (Nether, Undergarden) scan the center chunk's
 * sections instead, skipping any section whose palette has no terrain block, and any section that has no air in it or
 * in the neighbouring section a candidate needs (so solid rock and flooded caves cost one palette check each). Ceilings
 * get top slabs under one-block steps, mirroring floors. Only the center chunk is written; neighbours are only read.
 *
 * <p>Determinism: for a given center chunk and given neighbour contents the output is fixed (passes and cells are visited
 * in a fixed order, the settings come from the {@link TerrainSlabMap} snapshot, and slabChance is decided by a hash of
 * the position and world seed, not a random stream). Optimisations must keep it byte-identical;
 * TerraSlabsWorldgenGameTests checks that against hashes recorded from 0.2.5 (surface, floors) and 0.6.0 (caves). One
 * order dependence is inherited and kept on purpose: neighbour chunks are read as they are, so on a chunk seam the result
 * can depend on whether the neighbour has already been decorated (its plants, snow layer or slabs change its heights).
 * Vanilla features that cross chunk borders behave the same way.
 */
public class TerrainSlabFeature extends Feature<NoneFeatureConfiguration> {
    private static final int W = 18;

    public TerrainSlabFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    /** Everything one run needs. */
    private record Run(WorldGenLevel level, ChunkAccess chunk, ChunkPos chunkPos, TerrainSlabMap map, TerrainSlabMap.Settings settings,
                       @Nullable TerrainSlabMap.BiomeFilter biomes, long seed) {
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
        return run(level, chunkPos, map, map.settings(), map.biomeFilter(level.getLevel().dimension().location()));
    }

    /** Dev hook for the golden worldgen game tests: generation as in 0.5.x (surface or floors) with an explicit corner fill. */
    public static boolean placeForTest(WorldGenLevel level, ChunkPos chunkPos, boolean cornerFill) {
        return placeForTest(level, chunkPos, TerrainSlabMap.Settings.legacy(cornerFill), null);
    }

    /** Dev hook for game tests: runs the feature on one chunk with explicit settings and biome filter. */
    public static boolean placeForTest(WorldGenLevel level, ChunkPos chunkPos, TerrainSlabMap.Settings settings, @Nullable TerrainSlabMap.BiomeFilter biomes) {
        return run(level, chunkPos, TerrainSlabMap.get(), settings, biomes);
    }

    private static boolean run(WorldGenLevel level, ChunkPos chunkPos, TerrainSlabMap map, TerrainSlabMap.Settings settings,
                               @Nullable TerrainSlabMap.BiomeFilter biomes) {
        Run run = new Run(level, level.getChunk(chunkPos.x, chunkPos.z), chunkPos, map, settings, biomes, level.getSeed());
        boolean placed = false;
        if (level.dimensionType().hasCeiling()) {
            int bottom = level.getMinBuildHeight() + 1;
            int ceiling = level.getMinBuildHeight() + level.dimensionType().logicalHeight() - 3;
            if (settings.ceilingDimensionFloors()) {
                placed = scanFloors(run, bottom, ceiling, null, settings.slabChance());
            }
            if (settings.ceilingDimensionCeilings()) {
                placed |= scanCeilings(run, bottom, ceiling, null, settings.slabChance());
            }
            return placed;
        }
        boolean caves = settings.caveFloors() || settings.caveCeilings();
        // Highest non-air block per column, read before the surface pass changes the heightmap: cave cells lie below it.
        int[] surface = null;
        if (caves) {
            surface = new int[256];
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    surface[lz * 16 + lx] = run.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, lx, lz);
                }
            }
        }
        if (settings.surface()) {
            placed = placeOnSurface(run);
        }
        if (caves) {
            int bottom = Math.max(level.getMinBuildHeight() + 1, settings.caveMinY());
            int ceiling = Math.min(level.getMaxBuildHeight() - 3, settings.caveMaxY());
            double chance = settings.slabChance() * settings.caveChance();
            if (settings.caveFloors()) {
                placed |= scanFloors(run, bottom, ceiling, surface, chance);
            }
            if (settings.caveCeilings()) {
                placed |= scanCeilings(run, bottom, ceiling, surface, chance);
            }
        }
        return placed;
    }

    private static boolean placeOnSurface(Run run) {
        WorldGenLevel level = run.level;
        ChunkAccess chunk = run.chunk;
        TerrainSlabMap map = run.map;
        boolean cornerFill = run.settings.cornerFill();
        int minX = run.chunkPos.getMinBlockX();
        int minZ = run.chunkPos.getMinBlockZ();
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
                    placed |= place(run, entry, entry.slab(), pos.set(x, top, z), run.settings.slabChance());
                }
            }
        }
        return placed;
    }

    private static boolean hasAir(LevelChunkSection section) {
        return section.getStates().maybeHas(BlockState::isAir);
    }

    /**
     * Floors: a terrain block with two air blocks above it, at the foot of a one-block step. Terrain blocks are taken
     * from [bottom, ceiling]; with surfaceHeights, only those below their column's highest block (caves of open-sky
     * dimensions).
     */
    private static boolean scanFloors(Run run, int bottom, int ceiling, @Nullable int[] surfaceHeights, double chance) {
        ChunkAccess chunk = run.chunk;
        TerrainSlabMap map = run.map;
        int minX = run.chunkPos.getMinBlockX();
        int minZ = run.chunkPos.getMinBlockZ();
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
            // The two air blocks above a candidate lie in this section or the next: without air in either, none exists.
            if (!hasAir(section) && si + 1 < sections.length && !hasAir(sections[si + 1])) {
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
                        if (surfaceHeights != null && y >= surfaceHeights[lz * 16 + lx]) {
                            continue; // the surface pass handles it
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
                        if (floorEdge(run.level, chunk, map, probe, x, top, z, run.settings.cornerFill())) {
                            placed |= place(run, entry, entry.slab(), pos.set(x, top, z), chance);
                        }
                    }
                }
            }
        }
        return placed;
    }

    /**
     * Ceilings: a terrain block with two air blocks below it, under a one-block step down; the top slab hangs in the air
     * block right under it. Only entries with a ceiling slab (no grass-like cover, sand or gravel) hang.
     */
    private static boolean scanCeilings(Run run, int bottom, int ceiling, @Nullable int[] surfaceHeights, double chance) {
        ChunkAccess chunk = run.chunk;
        TerrainSlabMap map = run.map;
        int minX = run.chunkPos.getMinBlockX();
        int minZ = run.chunkPos.getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        LevelChunkSection[] sections = chunk.getSections();
        Predicate<BlockState> terrain = map::isTerrain;
        boolean placed = false;
        for (int si = 0; si < sections.length; si++) {
            LevelChunkSection section = sections[si];
            int sectionY = chunk.getSectionYFromSectionIndex(si) << 4;
            // The slab cell lies one below the terrain block: [bottom, ceiling] applies to it.
            if (section.hasOnlyAir() || sectionY + 15 < bottom + 1 || sectionY > ceiling + 1
                    || !section.getStates().maybeHas(terrain)) {
                continue;
            }
            // The two air blocks below a candidate lie in this section or the one under it.
            if (!hasAir(section) && si > 0 && !hasAir(sections[si - 1])) {
                continue;
            }
            for (int ly = 0; ly < 16; ly++) {
                int y = sectionY + ly;
                int hang = y - 1;
                if (hang < bottom || hang > ceiling) {
                    continue;
                }
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        BlockState state = section.getBlockState(lx, ly, lz);
                        if (state.isAir()) {
                            continue;
                        }
                        if (surfaceHeights != null && y >= surfaceHeights[lz * 16 + lx]) {
                            continue;
                        }
                        int x = minX + lx;
                        int z = minZ + lz;
                        if (!column(chunk, section, pos, x, z, lx, lz, sectionY, ly - 1).isAir()
                                || !column(chunk, section, pos, x, z, lx, lz, sectionY, ly - 2).isAir()) {
                            continue;
                        }
                        TerrainSlabMap.Entry entry = map.get(state.getBlock());
                        if (entry == null || entry.ceilingSlab() == null) {
                            continue;
                        }
                        if (ceilingEdge(run.level, chunk, map, probe, x, hang, z, run.settings.cornerFill())) {
                            placed |= place(run, null, entry.ceilingSlab(), pos.set(x, hang, z), chance);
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
        return ly >= 0 && ly < 16 ? section.getBlockState(lx, ly, lz) : chunk.getBlockState(pos.set(x, sectionY + ly, z));
    }

    /** One cardinal neighbour is a one-block terrain step up, and at least one is open at this height. */
    private static boolean floorEdge(WorldGenLevel level, ChunkAccess chunk, TerrainSlabMap map, BlockPos.MutableBlockPos probe,
                                     int x, int top, int z, boolean cornerFill) {
        return edge(level, chunk, map, probe, x, top, z, 1, cornerFill);
    }

    /** One cardinal neighbour is a one-block terrain step down from the ceiling, and at least one is open at this height. */
    private static boolean ceilingEdge(WorldGenLevel level, ChunkAccess chunk, TerrainSlabMap map, BlockPos.MutableBlockPos probe,
                                       int x, int hang, int z, boolean cornerFill) {
        return edge(level, chunk, map, probe, x, hang, z, -1, cornerFill);
    }

    /** away = +1: the step's open side is above it (floors); -1: below it (ceilings). */
    private static boolean edge(WorldGenLevel level, ChunkAccess chunk, TerrainSlabMap map, BlockPos.MutableBlockPos probe,
                                int x, int y, int z, int away, boolean cornerFill) {
        boolean open = false;
        boolean step = false;
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 2 ? -1 : d == 3 ? 1 : 0);
            int nz = z + (d == 0 ? -1 : d == 1 ? 1 : 0);
            BlockState side = read(level, chunk, probe.set(nx, y, nz));
            if (side.isAir()) {
                open = true;
            } else if (!step && map.isTerrain(side) && read(level, chunk, probe.set(nx, y + away, nz)).isAir()) {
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
                step = map.isTerrain(read(level, chunk, probe.set(nx, y, nz))) && read(level, chunk, probe.set(nx, y + away, nz)).isAir();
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

    /** Whether a candidate at (x, y, z) is kept, for a slab chance below 1: a hash of the position and world seed. */
    static boolean keep(long seed, int x, int y, int z, double chance) {
        if (chance >= 1.0) {
            return true;
        }
        if (chance <= 0.0) {
            return false;
        }
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 40) < (long) (chance * (1L << 24));
    }

    /** Places one slab if the slab chance and biome filter allow it. entry is null for ceiling slabs (no ground or snow). */
    private static boolean place(Run run, @Nullable TerrainSlabMap.Entry entry, BlockState slab, BlockPos pos, double chance) {
        if (!keep(run.seed, pos.getX(), pos.getY(), pos.getZ(), chance)) {
            return false;
        }
        WorldGenLevel level = run.level;
        if (run.biomes != null && run.biomes.excludes(level.getBiome(pos))) {
            return false;
        }
        if (entry != null && entry.snowy() && run.settings.snowySlabs() && level.getBiome(pos).value().coldEnoughToSnow(pos)) {
            slab = slab.setValue(BlockStateProperties.SNOWY, true);
        }
        level.setBlock(pos, slab, 2);
        if (entry != null && entry.ground() != null) {
            level.setBlock(pos.below(), entry.ground(), 2);
        }
        return true;
    }
}
