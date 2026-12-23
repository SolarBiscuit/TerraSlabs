package com.solarbiscuit.terraslabs;

import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.world.TerrainSlabFeature;
import com.solarbiscuit.terraslabs.world.TerrainSlabMap;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Golden worldgen check: the terrain slab feature runs on a 3x3 region of in-memory proto chunks filled with seeded
 * synthetic terrain (open sky and Nether-style floors), and the centre chunk's blocks are hashed. The expected hashes
 * were recorded from RatSlabs 0.2.5 (re-recorded for the terraslabs namespace in 0.4.0, output otherwise identical),
 * so any optimisation of the feature must produce byte-identical output. Neighbour chunks must be left untouched (the
 * feature only writes its own chunk). Cave generation (0.6.0) has its own hashes, recorded when it was added.
 */
@GameTestHolder(TerraSlabs.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TerraSlabsWorldgenGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();

    // Recorded from RatSlabs 0.2.5 with block ids mapped ratslabs: -> terraslabs: (vanilla-only dev classpath).
    private static final String SURFACE_CORNER_FILL = "4b98a7112d500d2d09b2451f1758d4ff8351e18ffa986da20b54c8e69b21417f";
    private static final String SURFACE_NO_CORNER_FILL = "8c7817a820ef9c5ddf0e502b9bda96b3540720622d8f5966b2dbb2fda18250c6";
    private static final String FLOORS_CORNER_FILL = "3192f1b8ed39b45e39b55448b97779be1095e5e8192ce79a33af914f2cf1a705";
    private static final String FLOORS_NO_CORNER_FILL = "cd05131beea5dbf5dd486dbf9bb6211b9b5455b76f97aeae08b85f7cac875ffc";
    // Recorded from TerraSlabs 0.6.0 (vanilla-only dev classpath).
    private static final String CAVES_FLOORS = "f12842081c1bd0b19a5135244accc2c9bf0302abe05ea549295f7059b09b2bff";
    private static final String CAVES_FLOORS_CEILINGS = "88e62a69a135f319c91fdc7a254b9ee02a8837621d8f772953a776ccd9b720ab";
    /** Highest block of every column of fillCaves: everything below it is cave. */
    private static final int CAVE_SURFACE = 100;

    private static final BlockState[] SURFACE_TOPS = {
            Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(),
            Blocks.SAND.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(), Blocks.STONE.defaultBlockState(),
            Blocks.COARSE_DIRT.defaultBlockState(), Blocks.PODZOL.defaultBlockState(), Blocks.MYCELIUM.defaultBlockState(),
            Blocks.OAK_PLANKS.defaultBlockState()
    };
    private static final BlockState[] FLOOR_TOPS = {
            Blocks.NETHERRACK.defaultBlockState(), Blocks.NETHERRACK.defaultBlockState(), Blocks.CRIMSON_NYLIUM.defaultBlockState(),
            Blocks.WARPED_NYLIUM.defaultBlockState(), Blocks.SOUL_SAND.defaultBlockState(), Blocks.SOUL_SOIL.defaultBlockState(),
            Blocks.BLACKSTONE.defaultBlockState(), Blocks.BASALT.defaultBlockState(), Blocks.NETHER_GOLD_ORE.defaultBlockState()
    };

    private TerraSlabsWorldgenGameTests() {
    }

    @GameTest(template = "empty")
    public static void terrainSlabsGoldenSurface(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(Level.OVERWORLD);
        check(helper, level, false, true, SURFACE_CORNER_FILL, "surface/cornerFill");
        check(helper, level, false, false, SURFACE_NO_CORNER_FILL, "surface/noCornerFill");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void terrainSlabsGoldenFloors(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(Level.NETHER);
        helper.assertTrue(level != null && level.dimensionType().hasCeiling(), "the Nether must be loaded for this test");
        check(helper, level, true, true, FLOORS_CORNER_FILL, "floors/cornerFill");
        check(helper, level, true, false, FLOORS_NO_CORNER_FILL, "floors/noCornerFill");
        helper.succeed();
    }

    private enum Terrain { SURFACE, FLOORS, CAVES }

    private static void check(GameTestHelper helper, ServerLevel level, boolean floors, boolean cornerFill, String expected, String name) {
        String actual = run(helper, level, floors ? Terrain.FLOORS : Terrain.SURFACE, TerrainSlabMap.Settings.legacy(cornerFill), null, true, name);
        helper.assertTrue(actual.equals(expected), name + ": worldgen output changed, hash " + actual + " expected " + expected);
    }

    private static List<ChunkAccess> chunks(ServerLevel level, ChunkPos center, Terrain terrain) {
        List<ChunkAccess> chunks = new ArrayList<>(9);
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                ProtoChunk chunk = new ProtoChunk(new ChunkPos(center.x + dx, center.z + dz), UpgradeData.EMPTY, level,
                        level.registryAccess().registryOrThrow(Registries.BIOME), null);
                switch (terrain) {
                    case SURFACE -> fillSurface(chunk);
                    case FLOORS -> fillFloors(chunk);
                    case CAVES -> fillCaves(chunk);
                }
                // A proto chunk starts at status EMPTY, and a region asked for the biome of a chunk before BIOMES asks
                // the live world instead, whose biome there depends on the test world's seed (and decides snowy slabs).
                // From BIOMES on, the chunk's own biomes (plains) are used, so the output is the same in every world.
                chunk.setStatus(ChunkStatus.BIOMES);
                chunks.add(chunk);
            }
        }
        return chunks;
    }

    /** Runs the feature on fresh chunks and returns the centre chunk's hash; checks neighbours are untouched. */
    private static String run(GameTestHelper helper, ServerLevel level, Terrain terrain, TerrainSlabMap.Settings settings,
                              TerrainSlabMap.BiomeFilter biomes, boolean expectPlaced, String name) {
        return runOn(helper, level, chunks(level, new ChunkPos(10_000, 10_000), terrain), settings, biomes, expectPlaced, name);
    }

    private static String runOn(GameTestHelper helper, ServerLevel level, List<ChunkAccess> chunks, TerrainSlabMap.Settings settings,
                                TerrainSlabMap.BiomeFilter biomes, boolean expectPlaced, String name) {
        ChunkPos center = chunks.get(4).getPos();
        String[] neighboursBefore = new String[9];
        for (int i = 0; i < 9; i++) {
            neighboursBefore[i] = i == 4 ? null : hash(chunks.get(i));
        }
        WorldGenRegion region = new WorldGenRegion(level, chunks, ChunkStatus.FEATURES, 1);
        boolean placed = TerrainSlabFeature.placeForTest(region, center, settings, biomes);
        helper.assertTrue(placed == expectPlaced, name + (expectPlaced ? ": no slab was placed" : ": slabs were placed"));
        for (int i = 0; i < 9; i++) {
            if (i != 4) {
                helper.assertTrue(neighboursBefore[i].equals(hash(chunks.get(i))), name + ": neighbour chunk " + i + " was modified");
            }
        }
        String actual = hash(chunks.get(4));
        LOGGER.info("TerraSlabs golden worldgen {} = {}", name, actual);
        return actual;
    }

    /** Counts slabs of one type in the centre chunk, below (or at and above) a height. */
    private static int countSlabs(ChunkAccess chunk, SlabType type, int minY, int maxY) {
        int count = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int y = Math.max(minY, chunk.getMinBuildHeight()); y <= Math.min(maxY, chunk.getMaxBuildHeight() - 1); y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = chunk.getBlockState(pos.set(minX + x, y, minZ + z));
                    if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == type) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /**
     * Cave floors (and, when on, ceilings) of an open-sky dimension get slabs; the surface pass does not reach them, the
     * output is the same on every run, and the 0.5.x behaviour (caves off) leaves the caves alone.
     */
    @GameTest(template = "empty")
    public static void terrainSlabsGoldenCaves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(Level.OVERWORLD);
        TerrainSlabMap.Settings legacy = TerrainSlabMap.Settings.legacy(true);
        ChunkPos center = new ChunkPos(10_000, 10_000);

        List<ChunkAccess> floors = chunks(level, center, Terrain.CAVES);
        String floorsHash = runOn(helper, level, floors, legacy.cavesOnly(true, false), null, true, "caves/floors");
        helper.assertTrue(countSlabs(floors.get(4), SlabType.BOTTOM, -64, CAVE_SURFACE - 1) > 20, "caves/floors: too few cave floor slabs");
        helper.assertTrue(countSlabs(floors.get(4), SlabType.TOP, -64, 400) == 0, "caves/floors: ceiling slabs placed with ceilings off");
        helper.assertTrue(countSlabs(floors.get(4), SlabType.BOTTOM, CAVE_SURFACE, 400) == 0, "caves/floors: cave pass touched the surface");
        helper.assertTrue(floorsHash.equals(run(helper, level, Terrain.CAVES, legacy.cavesOnly(true, false), null, true, "caves/floors again")),
                "caves/floors: output differs between two runs");

        List<ChunkAccess> both = chunks(level, center, Terrain.CAVES);
        String bothHash = runOn(helper, level, both, legacy.cavesOnly(true, true), null, true, "caves/floors+ceilings");
        helper.assertTrue(countSlabs(both.get(4), SlabType.TOP, -64, CAVE_SURFACE - 1) > 20, "caves/ceilings: too few ceiling slabs");

        // Caves off (0.5.x): only the surface may change.
        List<ChunkAccess> old = chunks(level, center, Terrain.CAVES);
        runOn(helper, level, old, legacy, null, false, "caves/off");
        helper.assertTrue(countSlabs(old.get(4), SlabType.BOTTOM, -64, CAVE_SURFACE - 1) == 0, "caves/off: cave slabs placed with caves off");

        helper.assertTrue(floorsHash.equals(CAVES_FLOORS), "caves/floors: worldgen output changed, hash " + floorsHash + " expected " + CAVES_FLOORS);
        helper.assertTrue(bothHash.equals(CAVES_FLOORS_CEILINGS),
                "caves/floors+ceilings: worldgen output changed, hash " + bothHash + " expected " + CAVES_FLOORS_CEILINGS);
        helper.succeed();
    }

    /** worldgen.disabledBiomes: plain entries apply everywhere, "dimension|..." entries only in that dimension. */
    @GameTest(template = "empty")
    public static void terrainSlabsBiomeBlacklist(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(Level.OVERWORLD);
        ResourceLocation overworld = Level.OVERWORLD.location();
        ResourceLocation nether = Level.NETHER.location();
        // Proto chunks made for tests are all plains (see chunks()).
        TerrainSlabMap.BiomeFilters everywhere = TerrainSlabMap.BiomeFilters.parse(List.of("minecraft:plains"));
        helper.assertTrue(everywhere.forDimension(overworld) != null && everywhere.forDimension(nether) != null, "plain entry should apply everywhere");
        run(helper, level, Terrain.SURFACE, TerrainSlabMap.Settings.legacy(true), everywhere.forDimension(overworld), false, "biomes/plains");

        TerrainSlabMap.BiomeFilters netherOnly = TerrainSlabMap.BiomeFilters.parse(List.of("minecraft:the_nether|minecraft:plains"));
        helper.assertTrue(netherOnly.forDimension(overworld) == null, "nether-only entry applied to the overworld");
        helper.assertTrue(netherOnly.forDimension(nether) != null, "nether-only entry missing in the nether");
        helper.assertTrue(netherOnly.forDimension(nether).excludes(level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS)),
                "nether-only entry does not exclude plains");

        TerrainSlabMap.BiomeFilters tagged = TerrainSlabMap.BiomeFilters.parse(List.of("minecraft:overworld|#minecraft:is_overworld"));
        run(helper, level, Terrain.SURFACE, TerrainSlabMap.Settings.legacy(true), tagged.forDimension(overworld), false, "biomes/#is_overworld");

        TerrainSlabMap.BiomeFilters other = TerrainSlabMap.BiomeFilters.parse(List.of("minecraft:desert", "#minecraft:is_ocean", "bad|", "|x"));
        run(helper, level, Terrain.SURFACE, TerrainSlabMap.Settings.legacy(true), other.forDimension(overworld), true, "biomes/desert");
        helper.succeed();
    }

    /** worldgen.slabChance thins slabs out by position (0 = none, 0.5 = about half), and the same input gives the same output. */
    @GameTest(template = "empty")
    public static void terrainSlabsChance(GameTestHelper helper) {
        ServerLevel level = helper.getLevel().getServer().getLevel(Level.OVERWORLD);
        TerrainSlabMap.Settings full = TerrainSlabMap.Settings.legacy(true);
        ChunkPos center = new ChunkPos(10_000, 10_000);
        List<ChunkAccess> all = chunks(level, center, Terrain.SURFACE);
        runOn(helper, level, all, full, null, true, "chance/1.0");
        int total = countSlabs(all.get(4), SlabType.BOTTOM, -64, 400);

        List<ChunkAccess> half = chunks(level, center, Terrain.SURFACE);
        String halfHash = runOn(helper, level, half, withChance(full, 0.5), null, true, "chance/0.5");
        int halved = countSlabs(half.get(4), SlabType.BOTTOM, -64, 400);
        helper.assertTrue(halved > total / 4 && halved < total * 3 / 4, "chance/0.5: " + halved + " of " + total + " slabs kept");
        helper.assertTrue(halfHash.equals(run(helper, level, Terrain.SURFACE, withChance(full, 0.5), null, true, "chance/0.5 again")),
                "chance/0.5: output differs between two runs");

        run(helper, level, Terrain.SURFACE, withChance(full, 0.0), null, false, "chance/0");
        helper.succeed();
    }

    private static TerrainSlabMap.Settings withChance(TerrainSlabMap.Settings s, double chance) {
        return new TerrainSlabMap.Settings(s.surface(), s.cornerFill(), chance, s.snowySlabs(), s.vegetationOnSlabs(), s.caveFloors(),
                s.caveCeilings(), s.caveMinY(), s.caveMaxY(), s.caveChance(), s.ceilingDimensionFloors(), s.ceilingDimensionCeilings());
    }

    /**
     * Vegetation features generate on grass slabs: flowers (simple_block), and berry bushes, whose patch checks for
     * grass_block one block down (the same check Farmer's Delight wild crops make with #minecraft:dirt). Pumpkins, which
     * would float above a slab, never do. Each runs on its own 17x17 platform of grass slabs, far from other tests.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void vegetationGeneratesOnSlabs(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block grassSlab = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(TerraSlabs.MOD_ID, "grass_slab"));
        helper.assertTrue(grassSlab != null && grassSlab != Blocks.AIR, "terraslabs:grass_slab is missing");
        Registry<ConfiguredFeature<?, ?>> features = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);

        int flowers = placeOnPlatform(helper, level, features, grassSlab, "flower_default", new BlockPos(12_000, 150, 12_000),
                state -> state.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS));
        int berries = placeOnPlatform(helper, level, features, grassSlab, "patch_berry_bush", new BlockPos(12_040, 150, 12_000),
                state -> state.is(Blocks.SWEET_BERRY_BUSH));
        int pumpkins = placeOnPlatform(helper, level, features, grassSlab, "patch_pumpkin", new BlockPos(12_080, 150, 12_000),
                state -> state.is(Blocks.PUMPKIN));
        helper.assertTrue(flowers > 0, "no flowers generated on grass slabs");
        helper.assertTrue(berries > 0, "no berry bushes generated on grass slabs");
        helper.assertTrue(pumpkins == 0, pumpkins + " pumpkins generated floating on grass slabs");
        helper.succeed();
    }

    /** Builds the platform, runs the feature a few times, and counts matching blocks (all of which must sit on a slab). */
    private static int placeOnPlatform(GameTestHelper helper, ServerLevel level, Registry<ConfiguredFeature<?, ?>> features, Block grassSlab,
                                       String feature, BlockPos origin, java.util.function.Predicate<BlockState> match) {
        ConfiguredFeature<?, ?> configured = features.get(new ResourceLocation("minecraft", feature));
        helper.assertTrue(configured != null, "missing configured feature minecraft:" + feature);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                level.setBlock(pos.setWithOffset(origin, dx, -2, dz), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(pos.setWithOffset(origin, dx, -1, dz), grassSlab.defaultBlockState(), 2);
                for (int dy = 0; dy <= 4; dy++) {
                    level.setBlock(pos.setWithOffset(origin, dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < 4; i++) {
            configured.place(level, level.getChunkSource().getGenerator(), random, origin);
        }
        int count = 0;
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                for (int dy = -4; dy <= 4; dy++) {
                    BlockState state = level.getBlockState(pos.setWithOffset(origin, dx, dy, dz));
                    if (match.test(state)) {
                        helper.assertTrue(dy == 0, feature + ": " + state + " generated off the slab platform at dy " + dy);
                        count++;
                    }
                }
            }
        }
        LOGGER.info("TerraSlabs vegetation on slabs: {} -> {}", feature, count);
        return count;
    }

    /** Small deterministic mixer (independent of JDK or Minecraft random implementations). */
    private static int mix(int x, int z, int salt) {
        int h = x * 0x27d4eb2d ^ z * 0x165667b1 ^ salt * 0x9e3779b9;
        h ^= h >>> 15;
        h *= 0x2c1b3c6d;
        h ^= h >>> 12;
        h *= 0x297a2d39;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    /** Terraced open-sky terrain: 3x3 plateaus at heights 64..68 with occasional pits and mixed top blocks. */
    private static void fillSurface(ProtoChunk chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = minX + lx;
                int z = minZ + lz;
                int top = 64 + mix(Math.floorDiv(x, 3), Math.floorDiv(z, 3), 1) % 5;
                if (mix(x, z, 2) % 23 == 0) {
                    top -= 1; // single-column pits
                }
                BlockState surface = SURFACE_TOPS[mix(Math.floorDiv(x, 2), Math.floorDiv(z, 2), 3) % SURFACE_TOPS.length];
                for (int y = 56; y <= top; y++) {
                    BlockState state = y == top ? surface : y >= top - 2 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
                    chunk.setBlockState(pos.set(x, y, z), state, false);
                }
            }
        }
    }

    /** Two stacked cave layers with stepped floors and ceilings, Nether-style blocks. */
    private static void fillFloors(ProtoChunk chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = minX + lx;
                int z = minZ + lz;
                int floor1 = 28 + mix(Math.floorDiv(x, 3), Math.floorDiv(z, 3), 4) % 4;
                int ceil1 = 40 + mix(Math.floorDiv(x, 4), Math.floorDiv(z, 4), 5) % 3;
                int floor2 = 62 + mix(Math.floorDiv(x, 2), Math.floorDiv(z, 3), 6) % 4;
                int ceil2 = 76 + mix(x, z, 7) % 2;
                BlockState top1 = FLOOR_TOPS[mix(Math.floorDiv(x, 2), Math.floorDiv(z, 2), 8) % FLOOR_TOPS.length];
                BlockState top2 = FLOOR_TOPS[mix(Math.floorDiv(x, 3), Math.floorDiv(z, 2), 9) % FLOOR_TOPS.length];
                chunk.setBlockState(pos.set(x, 0, z), Blocks.BEDROCK.defaultBlockState(), false);
                for (int y = 1; y <= 100; y++) {
                    BlockState state;
                    if ((y > floor1 && y < ceil1) || (y > floor2 && y < ceil2)) {
                        continue; // air
                    } else if (y == floor1) {
                        state = top1;
                    } else if (y == floor2) {
                        state = top2;
                    } else {
                        state = Blocks.NETHERRACK.defaultBlockState();
                    }
                    chunk.setBlockState(pos.set(x, y, z), state, false);
                }
            }
        }
    }

    private static final BlockState[] CAVE_FLOORS = {
            Blocks.STONE.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(), Blocks.TUFF.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(), Blocks.CALCITE.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.COAL_ORE.defaultBlockState()
    };

    /**
     * Open-sky terrain with caves: solid from y -60 up to a grass surface at CAVE_SURFACE, with a stone cave and a
     * deepslate cave (stepped floors and ceilings) and solid sections between them, which the scan must skip.
     */
    private static void fillCaves(ProtoChunk chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = minX + lx;
                int z = minZ + lz;
                int floor1 = 10 + mix(Math.floorDiv(x, 3), Math.floorDiv(z, 3), 11) % 4;
                int ceil1 = 22 + mix(Math.floorDiv(x, 3), Math.floorDiv(z, 2), 12) % 3;
                int floor2 = -40 + mix(Math.floorDiv(x, 2), Math.floorDiv(z, 3), 13) % 4;
                int ceil2 = -28 + mix(Math.floorDiv(x, 2), Math.floorDiv(z, 2), 14) % 3;
                BlockState top1 = CAVE_FLOORS[mix(Math.floorDiv(x, 2), Math.floorDiv(z, 2), 15) % CAVE_FLOORS.length];
                for (int y = -60; y <= CAVE_SURFACE; y++) {
                    BlockState state;
                    if ((y > floor1 && y < ceil1) || (y > floor2 && y < ceil2)) {
                        continue; // air
                    } else if (y == CAVE_SURFACE) {
                        state = Blocks.GRASS_BLOCK.defaultBlockState();
                    } else if (y >= CAVE_SURFACE - 2) {
                        state = Blocks.DIRT.defaultBlockState();
                    } else if (y == floor1) {
                        state = top1;
                    } else if (y < 0) {
                        state = Blocks.DEEPSLATE.defaultBlockState();
                    } else {
                        state = Blocks.STONE.defaultBlockState();
                    }
                    chunk.setBlockState(pos.set(x, y, z), state, false);
                }
            }
        }
    }

    private static String hash(ChunkAccess chunk) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        LevelChunkSection[] sections = chunk.getSections();
        for (int si = 0; si < sections.length; si++) {
            LevelChunkSection section = sections[si];
            digest.update((byte) si);
            if (section.hasOnlyAir()) {
                continue;
            }
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        digest.update(section.getBlockState(x, y, z).toString().getBytes(StandardCharsets.UTF_8));
                        digest.update((byte) 0);
                    }
                }
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
