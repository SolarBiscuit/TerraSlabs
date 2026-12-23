package com.solarbiscuit.terraslabs;

import com.solarbiscuit.terraslabs.support.SlabFences;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Random;

/** Fences at slab steps. Uses Diagonal Fences' oak fence when that mod is loaded, else vanilla's. */
@GameTestHolder(TerraSlabs.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TerraSlabsFenceGameTests {
    private static final String[] NAMES = {"north", "east", "south", "west", "north_east", "south_east", "south_west", "north_west"};
    private static final int EAST = 1;
    private static final int WEST = 3;

    private TerraSlabsFenceGameTests() {
    }

    private static Block fence() {
        ResourceLocation diagonal = new ResourceLocation("diagonalfences", "minecraft/oak_fence");
        return ForgeRegistries.BLOCKS.containsKey(diagonal) ? ForgeRegistries.BLOCKS.getValue(diagonal) : Blocks.OAK_FENCE;
    }

    private static void place(GameTestHelper helper, BlockPos pos, BlockState state) {
        BlockPos at = helper.absolutePos(pos);
        helper.getLevel().setBlock(at, Block.updateFromNeighbourShapes(state, helper.getLevel(), at), 3);
    }

    private static void fence(GameTestHelper helper, int x, int y, int z) {
        place(helper, new BlockPos(x, y, z), fence().defaultBlockState());
    }

    /** +slant, 0 (level) or -slant of an arm, or NaN when the fence has no arm there. */
    private static float arm(GameTestHelper helper, int x, int y, int z, int dir) {
        BlockPos at = helper.absolutePos(new BlockPos(x, y, z));
        BlockState state = helper.getLevel().getBlockState(at);
        BooleanProperty property = BooleanProperty.create(NAMES[dir]);
        if (!state.hasProperty(property) || !state.getValue(property)) {
            return Float.NaN;
        }
        float[] slants = SlabFences.slants(helper.getLevel(), at, state);
        return slants == null ? 0 : slants[dir];
    }

    private static void assertArm(GameTestHelper helper, int x, int y, int z, int dir, float expected) {
        float found = arm(helper, x, y, z, dir);
        helper.assertTrue(Float.compare(found, expected) == 0, "fence " + x + "," + y + "," + z + " " + NAMES[dir] + " arm: " + found + ", expected " + expected);
    }

    /** Ground, slab, full block: x=0 bare ground, x=1 a slab on it, x=2 ground one higher. Fences climb with it. */
    private static void terrain(GameTestHelper helper) {
        for (int x = 0; x < 3; x++) {
            helper.setBlock(new BlockPos(x, 1, 1), Blocks.STONE);
        }
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.STONE);
    }

    private static void assertClimb(GameTestHelper helper, int layers) {
        for (int i = 0; i < layers; i++) {
            assertArm(helper, 0, 2 + i, 1, EAST, 0.25F);
            assertArm(helper, 1, 3 + i, 1, WEST, -0.25F);
            assertArm(helper, 1, 3 + i, 1, EAST, 0.25F);
            assertArm(helper, 2, 3 + i, 1, WEST, -0.25F);
        }
    }

    @GameTest(template = "empty")
    public static void fencesFollowSlabStep(GameTestHelper helper) {
        terrain(helper);
        int[][] order = {{0, 2}, {1, 3}, {2, 3}};
        for (int layer = 0; layer < 2; layer++) {
            for (int[] f : order) {
                fence(helper, f[0], f[1] + layer, 1);
            }
            assertClimb(helper, layer + 1);
        }
        // The gap a player could walk through before: between the ground post and the slab post.
        BlockPos o = helper.absolutePos(BlockPos.ZERO);
        helper.assertFalse(helper.getLevel().noCollision(new AABB(o.getX() + 0.7, o.getY() + 2.5, o.getZ() + 0.9,
                o.getX() + 1.3, o.getY() + 4.3, o.getZ() + 2.1)), "a player fits between the fences at the step");
        helper.succeed();
    }

    /** Stacked first on the slab side, then the ground side from the top down: same result. */
    @GameTest(template = "empty")
    public static void fencesFollowSlabStepAnyOrder(GameTestHelper helper) {
        terrain(helper);
        for (int y = 4; y >= 3; y--) {
            fence(helper, 2, y, 1);
            fence(helper, 0, y - 1, 1);
        }
        for (int y = 3; y <= 4; y++) {
            fence(helper, 1, y, 1);
        }
        assertClimb(helper, 2);
        helper.succeed();
    }

    /** Swapping the slab for air or a full block, and back, moves the connections at once. */
    @GameTest(template = "empty")
    public static void fencesFollowSlabChanges(GameTestHelper helper) {
        terrain(helper);
        for (int i = 0; i < 2; i++) {
            fence(helper, 0, 2 + i, 1);
            fence(helper, 1, 3 + i, 1);
            fence(helper, 2, 3 + i, 1);
        }
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE);
        assertArm(helper, 0, 2, 1, EAST, 0); // the full block itself
        assertArm(helper, 0, 3, 1, EAST, 0);
        assertArm(helper, 1, 3, 1, WEST, 0);
        assertArm(helper, 1, 4, 1, WEST, Float.NaN);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE_SLAB);
        assertClimb(helper, 2);
        // Without the bottom ground fence the rest still stands where it was: the slab now lies beside nothing.
        helper.setBlock(new BlockPos(0, 2, 1), Blocks.AIR);
        assertArm(helper, 0, 3, 1, EAST, -0.25F);
        assertArm(helper, 1, 3, 1, WEST, 0.25F);
        fence(helper, 0, 2, 1);
        assertClimb(helper, 2);
        helper.succeed();
    }

    /** A gate cannot slant, so the fence beside it covers the whole half block. */
    @GameTest(template = "empty")
    public static void fenceMeetsGateAtSlabStep(GameTestHelper helper) {
        terrain(helper);
        fence(helper, 0, 2, 1);
        place(helper, new BlockPos(1, 3, 1), Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH));
        fence(helper, 2, 3, 1);
        assertArm(helper, 0, 2, 1, EAST, 0.5F);
        assertArm(helper, 2, 3, 1, WEST, -0.5F);
        helper.setBlock(new BlockPos(1, 3, 1), Blocks.AIR);
        assertArm(helper, 0, 2, 1, EAST, Float.NaN);
        assertArm(helper, 2, 3, 1, WEST, Float.NaN);
        helper.succeed();
    }

    /** With Diagonal Fences: a diagonal step, with slabs filling the corners as terrain does. */
    @GameTest(template = "empty")
    public static void diagonalFencesFollowSlabStep(GameTestHelper helper) {
        if (!fence().defaultBlockState().hasProperty(BooleanProperty.create(NAMES[5]))) {
            helper.succeed();
            return;
        }
        for (int x = 0; x < 2; x++) {
            for (int z = 0; z < 2; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                if (x + z > 0) {
                    helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE_SLAB);
                }
            }
        }
        fence(helper, 0, 2, 0);
        fence(helper, 1, 3, 1);
        assertArm(helper, 0, 2, 0, 5, 0.25F);
        assertArm(helper, 1, 3, 1, 7, -0.25F);
        // A straight connection takes over, and gives way again.
        fence(helper, 1, 3, 0);
        assertArm(helper, 0, 2, 0, 5, Float.NaN);
        assertArm(helper, 1, 3, 1, 7, Float.NaN);
        assertArm(helper, 0, 2, 0, EAST, 0.25F);
        helper.setBlock(new BlockPos(1, 3, 0), Blocks.AIR);
        assertArm(helper, 0, 2, 0, 5, 0.25F);
        assertArm(helper, 1, 3, 1, 7, -0.25F);
        helper.succeed();
    }

    private static String dump(GameTestHelper helper) {
        StringBuilder out = new StringBuilder();
        for (int y = 4; y >= 1; y--) {
            for (int z = 0; z < 3; z++) {
                for (int x = 0; x < 3; x++) {
                    BlockState state = helper.getBlockState(new BlockPos(x, y, z));
                    out.append(ForgeRegistries.BLOCKS.getKey(state.getBlock()).getPath());
                    for (String name : NAMES) {
                        BooleanProperty property = BooleanProperty.create(name);
                        if (state.hasProperty(property) && state.getValue(property)) {
                            out.append(',').append(name);
                        }
                    }
                    out.append(" | ");
                }
                out.append(" y=").append(y).append(" z=").append(z).append('\n');
            }
        }
        return out.toString();
    }

    /** Random edits: every fence always holds exactly the connections its surroundings give, and both ends agree. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void randomFenceEditsStayConsistent(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockState[] palette = {Blocks.AIR.defaultBlockState(), Blocks.AIR.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState(),
                Blocks.STONE_SLAB.defaultBlockState(), Blocks.STONE.defaultBlockState(), fence().defaultBlockState(), fence().defaultBlockState(),
                fence().defaultBlockState(), fence().defaultBlockState(), Blocks.NETHER_BRICK_FENCE.defaultBlockState(),
                Blocks.OAK_FENCE_GATE.defaultBlockState(), Blocks.COBBLESTONE_WALL.defaultBlockState()};
        Random random = new Random(20261214);
        for (int step = 0; step < 6000; step++) {
            BlockPos edit = new BlockPos(random.nextInt(3), 1 + random.nextInt(4), random.nextInt(3));
            BlockState before = level.getBlockState(helper.absolutePos(edit));
            place(helper, edit, palette[random.nextInt(palette.length)]);
            for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 2, 4, 2)) {
                BlockPos at = helper.absolutePos(pos);
                BlockState state = level.getBlockState(at);
                if (!(state.getBlock() instanceof FenceBlock)) {
                    continue;
                }
                BlockState shaped = Block.updateFromNeighbourShapes(state, level, at);
                helper.assertTrue(shaped == state, "step " + step + ": stale fence at " + pos.toShortString() + ": " + state + " should be " + shaped
                        + " after " + edit.toShortString() + " changed from " + before + " to " + level.getBlockState(helper.absolutePos(edit)) + "\n" + dump(helper));
                float[] slants = SlabFences.slants(level, at, state);
                double height = at.getY() + SlabSupport.yOffset(state, level, at);
                for (int dir = 0; slants != null && dir < 8; dir++) {
                    if (slants[dir] == 0) {
                        continue;
                    }
                    int opposite = dir < 4 ? (dir + 2) % 4 : 4 + (dir - 2) % 4;
                    boolean met = false;
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos otherPos = at.offset(SlabFences.DX[dir], dy, SlabFences.DZ[dir]);
                        BlockState other = level.getBlockState(otherPos);
                        double end = height + slants[dir] - otherPos.getY() - SlabSupport.yOffset(other, level, otherPos);
                        if (other.getBlock() instanceof FenceBlock) {
                            float[] back = SlabFences.slants(level, otherPos, other);
                            BooleanProperty property = BooleanProperty.create(NAMES[opposite]);
                            met |= back != null && other.hasProperty(property) && other.getValue(property) && back[opposite] == end;
                        } else {
                            met |= other.getBlock() instanceof FenceGateBlock && end == 0;
                        }
                    }
                    helper.assertTrue(met, "step " + step + ": " + NAMES[dir] + " rail at " + pos.toShortString() + " slants to nothing after " + edit.toShortString() + " changed from " + before + "\n" + dump(helper));
                }
            }
        }
        helper.succeed();
    }
}
