package com.solarbiscuit.ratslabs;

import com.mojang.logging.LogUtils;
import com.solarbiscuit.ratslabs.world.TerrainSlabFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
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
 * were recorded from RatSlabs 0.2.5, so any optimisation of the feature must produce byte-identical output. Neighbour
 * chunks must be left untouched (the feature only writes its own chunk).
 */
@GameTestHolder(RatSlabs.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RatSlabsWorldgenGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();

    // Recorded from 0.2.5 (vanilla-only dev classpath: 46 terrain slabs).
    private static final String SURFACE_CORNER_FILL = "1239c0ca2e1cbc20e243f801cc5970ac98d6fee88731b994d2ac25f59ec05090";
    private static final String SURFACE_NO_CORNER_FILL = "4b6d5652b6e33b7f7595fb0fc2c087a734f56441b73a9e297c997d17fa2f622c";
    private static final String FLOORS_CORNER_FILL = "a0ff80d5a9872558839988e61055224888fe745e5bf5346e9098433b35cb31fd";
    private static final String FLOORS_NO_CORNER_FILL = "ba5ad321135efbc05668dfce982d23b2268277567f5b36bc1ab9a6d3c12f40fb";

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

    private RatSlabsWorldgenGameTests() {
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

    private static void check(GameTestHelper helper, ServerLevel level, boolean floors, boolean cornerFill, String expected, String name) {
        ChunkPos center = new ChunkPos(10_000, 10_000);
        List<ChunkAccess> chunks = new ArrayList<>(9);
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                ProtoChunk chunk = new ProtoChunk(new ChunkPos(center.x + dx, center.z + dz), UpgradeData.EMPTY, level,
                        level.registryAccess().registryOrThrow(Registries.BIOME), null);
                if (floors) {
                    fillFloors(chunk);
                } else {
                    fillSurface(chunk);
                }
                chunks.add(chunk);
            }
        }
        String[] neighboursBefore = new String[9];
        for (int i = 0; i < 9; i++) {
            neighboursBefore[i] = i == 4 ? null : hash(chunks.get(i));
        }
        WorldGenRegion region = new WorldGenRegion(level, chunks, ChunkStatus.FEATURES, 1);
        boolean placed = TerrainSlabFeature.placeForTest(region, center, cornerFill);
        helper.assertTrue(placed, name + ": no slab was placed");
        for (int i = 0; i < 9; i++) {
            if (i != 4) {
                helper.assertTrue(neighboursBefore[i].equals(hash(chunks.get(i))), name + ": neighbour chunk " + i + " was modified");
            }
        }
        String actual = hash(chunks.get(4));
        LOGGER.info("RatSlabs golden worldgen {} = {}", name, actual);
        helper.assertTrue(actual.equals(expected), name + ": worldgen output changed, hash " + actual + " expected " + expected);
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
