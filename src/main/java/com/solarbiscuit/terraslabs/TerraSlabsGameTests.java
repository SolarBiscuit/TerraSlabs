package com.solarbiscuit.terraslabs;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.legacy.LegacyIds;
import com.solarbiscuit.terraslabs.mixed.MixedSlabBlockEntity;
import com.solarbiscuit.terraslabs.pack.GeneratedContent;
import com.solarbiscuit.terraslabs.slab.SlabSource;
import com.solarbiscuit.terraslabs.slab.SlabSources;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Redstone, recipe and slab-support checks (Forge only loads game tests when they are enabled), run with
 * ./gradlew runGameTestServer, with and without Alternate Current on the classpath. Worldgen output is checked
 * separately by TerraSlabsWorldgenGameTests.
 */
@GameTestHolder(TerraSlabs.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TerraSlabsGameTests {
    private static final String MOD_ID = TerraSlabs.MOD_ID;
    private static final Logger LOGGER = LogUtils.getLogger();

    private TerraSlabsGameTests() {
    }

    /** Ids saved by RatSlabs (before 0.4.0) resolve to the renamed blocks, items and block entity type. */
    @GameTest(template = "empty")
    public static void legacyIdsResolve(GameTestHelper helper) {
        for (String path : new String[]{"grass_slab", "dirt_slab", "mixed_slab", "mixed_slab_translucent"}) {
            ResourceLocation legacy = new ResourceLocation(LegacyIds.LEGACY_ID, path);
            Block expected = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(MOD_ID, path));
            helper.assertTrue(expected != Blocks.AIR, "missing terraslabs:" + path);
            helper.assertTrue(BuiltInRegistries.BLOCK.get(legacy) == expected, "block alias " + legacy + " does not resolve");
            helper.assertTrue(BuiltInRegistries.BLOCK.byNameCodec().parse(NbtOps.INSTANCE, StringTag.valueOf(legacy.toString()))
                    .result().orElse(null) == expected, "palette codec does not resolve " + legacy);
            if (!path.startsWith("mixed")) {
                helper.assertTrue(BuiltInRegistries.ITEM.get(legacy) == expected.asItem(), "item alias " + legacy + " does not resolve");
            }
        }
        helper.assertTrue(BuiltInRegistries.BLOCK_ENTITY_TYPE.get(new ResourceLocation(LegacyIds.LEGACY_ID, "mixed_slab"))
                == TerraSlabs.MIXED_SLAB_ENTITY.get(), "block entity alias does not resolve");
        helper.succeed();
    }

    /** A mixed slab saved by RatSlabs keeps both halves: they are stored as block state NBT naming ratslabs blocks. */
    @GameTest(template = "empty")
    public static void legacyMixedSlabHalvesLoad(GameTestHelper helper) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", LegacyIds.LEGACY_ID + ":mixed_slab");
        CompoundTag bottom = new CompoundTag();
        bottom.putString("Name", LegacyIds.LEGACY_ID + ":dirt_slab");
        CompoundTag bottomProps = new CompoundTag();
        bottomProps.putString("type", "bottom");
        bottomProps.putString("waterlogged", "false");
        bottom.put("Properties", bottomProps);
        CompoundTag top = new CompoundTag();
        top.putString("Name", "minecraft:stone_slab");
        CompoundTag topProps = new CompoundTag();
        topProps.putString("type", "top");
        topProps.putString("waterlogged", "false");
        top.put("Properties", topProps);
        tag.put("bottom", bottom);
        tag.put("top", top);
        MixedSlabBlockEntity entity = new MixedSlabBlockEntity(BlockPos.ZERO, TerraSlabs.MIXED_SLAB.get().defaultBlockState());
        entity.load(tag);
        Block dirtSlab = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(MOD_ID, "dirt_slab"));
        helper.assertTrue(entity.bottom().is(dirtSlab), "legacy bottom half read back as " + entity.bottom());
        helper.assertTrue(entity.bottom().getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM, "bottom half lost its properties");
        helper.assertTrue(entity.top().is(Blocks.STONE_SLAB), "top half read back as " + entity.top());
        helper.succeed();
    }

    /** The cached bottom/top slab bits agree with the slab_type property for every registered block state. */
    @GameTest(template = "empty")
    public static void slabFlagsMatchProperties(GameTestHelper helper) {
        int slabs = 0;
        for (Block block : ForgeRegistries.BLOCKS) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                boolean has = state.hasProperty(BlockStateProperties.SLAB_TYPE);
                boolean bottom = has && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM;
                boolean top = has && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP;
                if (SlabSupport.isBottomSlab(state) != bottom || SlabSupport.isTopSlab(state) != top) {
                    helper.fail("slab bits wrong for " + state);
                }
                if (bottom) {
                    slabs++;
                }
            }
        }
        helper.assertTrue(slabs > 50, "expected many bottom slab states, found " + slabs);
        helper.succeed();
    }

    /**
     * A fence on a slab has different outline and collision shapes; both must come out moved down half a block, from
     * the cache on repeated calls (same instance), however the calls are interleaved.
     */
    @GameTest(template = "empty")
    public static void loweredShapesAreCachedPerShape(GameTestHelper helper) {
        floor(helper, 2);
        helper.setBlock(new BlockPos(0, 2, 1), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(0, 3, 1), Blocks.OAK_FENCE);
        BlockPos fence = helper.absolutePos(new BlockPos(0, 3, 1));
        BlockState state = helper.getLevel().getBlockState(fence);
        VoxelShape outline = state.getShape(helper.getLevel(), fence);
        VoxelShape collision = state.getCollisionShape(helper.getLevel(), fence);
        helper.assertTrue(Math.abs(outline.min(Direction.Axis.Y) + 0.5) < 1.0E-6, "outline not lowered: " + outline.bounds());
        helper.assertTrue(Math.abs(collision.min(Direction.Axis.Y) + 0.5) < 1.0E-6, "collision not lowered: " + collision.bounds());
        helper.assertTrue(collision.max(Direction.Axis.Y) > outline.max(Direction.Axis.Y), "fence collision should be taller than its outline");
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(state.getShape(helper.getLevel(), fence) == outline, "outline shape was rebuilt");
            helper.assertTrue(state.getCollisionShape(helper.getLevel(), fence) == collision, "collision shape was rebuilt");
        }
        // Without the slab the fence is back at full height.
        helper.setBlock(new BlockPos(0, 2, 1), Blocks.STONE);
        VoxelShape unlowered = helper.getLevel().getBlockState(fence).getShape(helper.getLevel(), fence);
        helper.assertTrue(Math.abs(unlowered.min(Direction.Axis.Y)) < 1.0E-6, "fence still lowered without a slab");
        helper.succeed();
    }

    /** Logs a digest of the generated data pack; two launches must log the same value (byte-identical output). */
    @GameTest(template = "empty")
    public static void generatedPackDigest(GameTestHelper helper) {
        LOGGER.info("TerraSlabs generated pack digest (server data) = {}", GeneratedContent.contentDigest(PackType.SERVER_DATA));
        helper.succeed();
    }

    private static void floor(GameTestHelper helper, int length) {
        for (int x = 0; x < length; x++) {
            helper.setBlock(new BlockPos(x, 1, 1), Blocks.STONE);
        }
    }

    /** Redstone block -> ground dust -> slab dust -> ground dust -> slab dust -> ground dust: power steps down by one. */
    @GameTest(template = "empty")
    public static void dustUpAndDownSlabSteps(GameTestHelper helper) {
        floor(helper, 7);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.STONE_SLAB);
        BlockState dust = Blocks.REDSTONE_WIRE.defaultBlockState();
        helper.setBlock(new BlockPos(1, 2, 1), dust);
        helper.setBlock(new BlockPos(2, 3, 1), dust);
        helper.setBlock(new BlockPos(3, 2, 1), dust);
        helper.setBlock(new BlockPos(4, 3, 1), dust);
        helper.setBlock(new BlockPos(5, 2, 1), dust);
        helper.setBlock(new BlockPos(0, 2, 1), Blocks.REDSTONE_BLOCK);
        helper.succeedWhen(() -> {
            helper.assertBlockProperty(new BlockPos(1, 2, 1), RedStoneWireBlock.POWER, 15);
            helper.assertBlockProperty(new BlockPos(2, 3, 1), RedStoneWireBlock.POWER, 14);
            helper.assertBlockProperty(new BlockPos(3, 2, 1), RedStoneWireBlock.POWER, 13);
            helper.assertBlockProperty(new BlockPos(4, 3, 1), RedStoneWireBlock.POWER, 12);
            helper.assertBlockProperty(new BlockPos(5, 2, 1), RedStoneWireBlock.POWER, 11);
        });
    }

    /**
     * Lever on a slab -> dust on the next slab -> up a one-block step (a slab on top of a block) -> down the step's
     * side, round a corner, onto dust on another slab.
     */
    @GameTest(template = "empty")
    public static void dustOverStepBetweenSlabs(GameTestHelper helper) {
        stepLayout(helper, Blocks.STONE.defaultBlockState());
    }

    /** As above, with a top slab under the step's bottom slab. */
    @GameTest(template = "empty")
    public static void dustOverSlabStackStep(GameTestHelper helper) {
        stepLayout(helper, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
    }

    /** The step layout built in play order: lever switched on first, then dust placed piece by piece, then toggled. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void dustOverStepPlacedInOrder(GameTestHelper helper) {
        dustOverStepPlaced(helper, false);
    }

    /** As above, laying the dust from the far end back towards the lever. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void dustOverStepPlacedReversed(GameTestHelper helper) {
        dustOverStepPlaced(helper, true);
    }

    private static void dustOverStepPlaced(GameTestHelper helper, boolean reversed) {
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 2; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        helper.setBlock(new BlockPos(0, 2, 0), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(1, 2, 0), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 3, 1), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(3, 2, 1), Blocks.OAK_SLAB);
        BlockPos leverPos = new BlockPos(0, 3, 0);
        helper.setBlock(leverPos, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.FACING, Direction.NORTH).setValue(LeverBlock.POWERED, true));
        BlockPos[] path = {new BlockPos(1, 3, 0), new BlockPos(1, 4, 1), new BlockPos(2, 3, 1), new BlockPos(3, 3, 1)};
        int[] order = reversed ? new int[] {3, 2, 1, 0} : new int[] {0, 1, 2, 3};
        helper.startSequence()
                .thenExecuteAfter(2, () -> helper.setBlock(path[order[0]], Blocks.REDSTONE_WIRE))
                .thenExecuteAfter(2, () -> helper.setBlock(path[order[1]], Blocks.REDSTONE_WIRE))
                .thenExecuteAfter(2, () -> helper.setBlock(path[order[2]], Blocks.REDSTONE_WIRE))
                .thenExecuteAfter(2, () -> helper.setBlock(path[order[3]], Blocks.REDSTONE_WIRE))
                .thenExecuteAfter(2, () -> assertPower(helper, path, 15, 14, 13, 12))
                .thenExecute(() -> helper.pullLever(leverPos))
                .thenExecuteAfter(2, () -> assertPower(helper, path, 0, 0, 0, 0))
                .thenExecute(() -> helper.pullLever(leverPos))
                .thenExecuteAfter(2, () -> assertPower(helper, path, 15, 14, 13, 12))
                .thenSucceed();
    }

    private static void assertPower(GameTestHelper helper, BlockPos[] path, int... power) {
        for (int i = 0; i < path.length; i++) {
            helper.assertBlockProperty(path[i], RedStoneWireBlock.POWER, power[i]);
        }
    }

    private static void stepLayout(GameTestHelper helper, BlockState stepBase) {
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 2; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        helper.setBlock(new BlockPos(0, 2, 0), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(1, 2, 0), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(1, 2, 1), stepBase);
        helper.setBlock(new BlockPos(1, 3, 1), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.OAK_SLAB);
        helper.setBlock(new BlockPos(3, 2, 1), Blocks.OAK_SLAB);
        BlockState dust = Blocks.REDSTONE_WIRE.defaultBlockState();
        helper.setBlock(new BlockPos(1, 3, 0), dust);
        helper.setBlock(new BlockPos(1, 4, 1), dust);
        helper.setBlock(new BlockPos(2, 3, 1), dust);
        helper.setBlock(new BlockPos(3, 3, 1), dust);
        helper.setBlock(new BlockPos(0, 3, 0), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.FACING, Direction.NORTH).setValue(LeverBlock.POWERED, true));
        helper.succeedWhen(() -> {
            helper.assertBlockProperty(new BlockPos(1, 3, 0), RedStoneWireBlock.POWER, 15);
            helper.assertBlockProperty(new BlockPos(1, 4, 1), RedStoneWireBlock.POWER, 14);
            helper.assertBlockProperty(new BlockPos(2, 3, 1), RedStoneWireBlock.POWER, 13);
            helper.assertBlockProperty(new BlockPos(3, 3, 1), RedStoneWireBlock.POWER, 12);
        });
    }

    /** Slab recipes follow vanilla's ratios: 3 -> 6 crafting, 1 -> 2 stonecutting, and 2 slabs back to 1 block. */
    @GameTest(template = "empty")
    public static void slabRecipeRatios(GameTestHelper helper) {
        RecipeManager recipes = helper.getLevel().getRecipeManager();
        assertRecipe(helper, recipes, "grass_slab", "terraslabs:grass_slab", 6);
        assertRecipe(helper, recipes, "deepslate_slab", "terraslabs:deepslate_slab", 6);
        assertRecipe(helper, recipes, "deepslate_slab_from_stonecutting", "terraslabs:deepslate_slab", 2);
        if (!ModList.get().isLoaded("quark")) {
            assertRecipe(helper, recipes, "grass_slab_to_block", "minecraft:grass_block", 1);
            assertRecipe(helper, recipes, "deepslate_slab_to_block", "minecraft:deepslate", 1);
        }
        helper.assertTrue(recipes.byKey(new ResourceLocation(TerraSlabs.MOD_ID, "farmland_slab")).isEmpty(),
                "farmland slabs should not be craftable");
        helper.assertTrue(recipes.byKey(new ResourceLocation(TerraSlabs.MOD_ID, "dirt_slab_from_stonecutting")).isEmpty(),
                "dirt is not cut in a stonecutter");
        helper.succeed();
    }

    private static void assertRecipe(GameTestHelper helper, RecipeManager recipes, String path, String result, int count) {
        Recipe<?> recipe = recipes.byKey(new ResourceLocation(TerraSlabs.MOD_ID, path)).orElse(null);
        helper.assertTrue(recipe != null, "missing recipe " + path);
        ItemStack out = recipe.getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(ForgeRegistries.ITEMS.getKey(out.getItem()).toString().equals(result) && out.getCount() == count,
                path + " makes " + out.getCount() + " " + ForgeRegistries.ITEMS.getKey(out.getItem()) + ", expected " + count + " " + result);
    }

    /** A lever standing on a slab powers dust on the ground beside the slab, and switching it off unpowers it. */
    @GameTest(template = "empty")
    public static void leverOnSlabPowersDustBeside(GameTestHelper helper) {
        floor(helper, 4);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(2, 2, 1), Blocks.REDSTONE_WIRE);
        helper.setBlock(new BlockPos(3, 2, 1), Blocks.REDSTONE_WIRE);
        BlockState lever = Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR)
                .setValue(LeverBlock.FACING, Direction.EAST);
        BlockPos leverPos = new BlockPos(1, 3, 1);
        helper.setBlock(leverPos, lever.setValue(LeverBlock.POWERED, true));
        helper.runAfterDelay(5, () -> {
            helper.assertBlockProperty(new BlockPos(2, 2, 1), RedStoneWireBlock.POWER, 15);
            helper.assertBlockProperty(new BlockPos(3, 2, 1), RedStoneWireBlock.POWER, 14);
            helper.setBlock(leverPos, lever.setValue(LeverBlock.POWERED, false));
            helper.runAfterDelay(5, () -> {
                helper.assertBlockProperty(new BlockPos(2, 2, 1), RedStoneWireBlock.POWER, 0);
                helper.succeed();
            });
        });
    }

    /** Each vanilla decoration group sits half a block lower on a bottom slab, or hangs half a block higher under a top slab. */
    @GameTest(template = "empty")
    public static void decorationsSitOnAndHangFromSlabs(GameTestHelper helper) {
        BlockState[] lowered = {
                Blocks.OAK_SIGN.defaultBlockState(), Blocks.WHITE_BANNER.defaultBlockState(), Blocks.SKELETON_SKULL.defaultBlockState(),
                Blocks.CAKE.defaultBlockState(), Blocks.TURTLE_EGG.defaultBlockState(), Blocks.SNIFFER_EGG.defaultBlockState(),
                Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.UP),
                Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR),
                Blocks.BIG_DRIPLEAF.defaultBlockState()
        };
        for (int i = 0; i < lowered.length; i++) {
            BlockPos slab = new BlockPos(i % 3, 1, i / 3);
            helper.setBlock(slab, Blocks.STONE_SLAB);
            helper.setBlock(slab.above(), lowered[i]);
        }
        BlockState[] raised = {
                Blocks.OAK_HANGING_SIGN.defaultBlockState(),
                Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING),
                Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
        };
        BlockState topSlab = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        for (int i = 0; i < raised.length; i++) {
            BlockPos slab = new BlockPos(i, 5, 4);
            helper.setBlock(slab, topSlab);
            helper.setBlock(slab.below(), raised[i]);
        }
        Level level = helper.getLevel();
        for (int i = 0; i < lowered.length; i++) {
            BlockPos pos = helper.absolutePos(new BlockPos(i % 3, 2, i / 3));
            BlockState state = level.getBlockState(pos);
            helper.assertTrue(state.is(lowered[i].getBlock()), lowered[i] + " did not stay on its slab: " + state);
            helper.assertTrue(SlabSupport.yOffset(state, level, pos) == -0.5, state + " is not lowered onto the bottom slab");
        }
        for (int i = 0; i < raised.length; i++) {
            BlockPos pos = helper.absolutePos(new BlockPos(i, 4, 4));
            BlockState state = level.getBlockState(pos);
            helper.assertTrue(state.is(raised[i].getBlock()), raised[i] + " did not stay under its slab: " + state);
            helper.assertTrue(state.canSurvive(level, pos), state + " cannot hang under a top slab");
            helper.assertTrue(SlabSupport.yOffset(state, level, pos) == 0.5, state + " is not raised under the top slab");
        }
        helper.succeed();
    }

    /**
     * Blocks that ask their own canSurvive from neighborChanged or tick (BeachParty's seashells) would remove themselves
     * from a slab. While such a call runs (the guard), removal is refused if the block survives on the slab, and allowed
     * when the slab is gone. A candle stands in: its own canSurvive is false on a bottom slab.
     */
    @GameTest(template = "empty")
    public static void survivalGuardKeepsBlocksOnSlabs(GameTestHelper helper) {
        Level level = helper.getLevel();
        BlockPos slab = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos candle = slab.above();
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.CANDLE);
        BlockState state = level.getBlockState(candle);
        helper.assertTrue(state.is(Blocks.CANDLE), "candle was not placed on the slab");
        helper.assertTrue(!state.getBlock().canSurvive(state, level, candle), "the candle's own canSurvive should fail on a slab");
        helper.assertTrue(state.canSurvive(level, candle), "the hooked canSurvive should accept the slab");

        BlockPos previous = SlabSupport.guardBegin(candle);
        try {
            helper.assertTrue(!level.destroyBlock(candle, false), "guarded destroyBlock removed a block that survives on its slab");
            helper.assertTrue(!level.removeBlock(candle, false), "guarded removeBlock removed a block that survives on its slab");
        } finally {
            SlabSupport.guardEnd(previous);
        }
        helper.assertTrue(level.getBlockState(candle).is(Blocks.CANDLE), "candle is gone after guarded removal");

        // Not guarded: removal works as usual.
        helper.assertTrue(level.destroyBlock(candle, false), "unguarded destroyBlock was refused");

        // Guarded, but the slab is gone: the block really cannot stay, so it is removed.
        level.setBlock(candle, Blocks.CANDLE.defaultBlockState(), 2 | 16);
        level.setBlock(slab, Blocks.AIR.defaultBlockState(), 2 | 16);
        previous = SlabSupport.guardBegin(candle);
        try {
            helper.assertTrue(level.destroyBlock(candle, false), "guarded destroyBlock kept a block whose slab is gone");
        } finally {
            SlabSupport.guardEnd(previous);
        }
        helper.succeed();
    }

    /**
     * T-TS-001: the light engine asks for shapes on a worker thread while the server thread may be waiting for that light.
     * Here the server thread waits for the worker, so any block read that needs the server thread times out.
     */
    @GameTest(template = "empty")
    public static void offsetsNeverWaitForTheServerThread(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockState up = Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.UP);
        BlockState down = up.setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN);
        // Two high, so the walk down (and up) the stack is covered too.
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(1, 2, 1), up);
        helper.setBlock(new BlockPos(1, 3, 1), up);
        helper.setBlock(new BlockPos(3, 5, 1), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        helper.setBlock(new BlockPos(3, 4, 1), down);
        helper.setBlock(new BlockPos(3, 3, 1), down);
        BlockPos lowered = helper.absolutePos(new BlockPos(1, 3, 1));
        BlockPos raised = helper.absolutePos(new BlockPos(3, 3, 1));
        BlockState loweredState = level.getBlockState(lowered);
        BlockState raisedState = level.getBlockState(raised);

        // A loaded chunk: the same answers as on the server thread.
        helper.assertTrue(offThread(helper, () -> SlabSupport.yOffset(loweredState, level, lowered)) == -0.5, "not lowered off the server thread");
        helper.assertTrue(offThread(helper, () -> SlabSupport.yOffset(raisedState, level, raised)) == 0.5, "not raised off the server thread");
        VoxelShape shape = loweredState.getShape(level, lowered);
        helper.assertTrue(offThread(helper, () -> loweredState.getShape(level, lowered)).bounds().equals(shape.bounds()),
                "another shape off the server thread");

        // A chunk that is not loaded: no offset, and it stays unloaded.
        BlockPos far = lowered.offset(100_000, 0, 100_000);
        helper.assertTrue(!level.hasChunkAt(far), "the far chunk is loaded, so it tests nothing");
        helper.assertTrue(offThread(helper, () -> SlabSupport.yOffset(up, level, far)) == 0, "offset in an unloaded chunk");
        helper.assertTrue(offThread(helper, () -> SlabSupport.yOffset(down, level, far)) == 0, "offset in an unloaded chunk");
        helper.assertTrue(!level.hasChunkAt(far), "asking for an offset loaded a chunk");
        helper.succeed();
    }

    /** Runs a task on another thread while this one waits; fails the test when the task needs this thread to go on. */
    private static <T> T offThread(GameTestHelper helper, Supplier<T> task) {
        try {
            return CompletableFuture.supplyAsync(task).get(5, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            helper.fail("a block offset waits for the server thread (T-TS-001)");
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("unreachable");
    }

    /** extra_sources.json: the file the mod writes is strict JSON, untouched old files are replaced, edited ones only read. */
    @GameTest(template = "empty")
    public static void extraSourcesFileFormats(GameTestHelper helper) {
        try {
            Path dir = Files.createTempDirectory("terraslabs-test");
            Path file = dir.resolve("extra_sources.json");
            helper.assertTrue(SlabSources.readExtraSources(file).isEmpty(), "a new file has entries");
            String template = Files.readString(file);
            // Unlike JsonParser, a type adapter is strict: comments and trailing commas fail.
            JsonObject json = new Gson().getAdapter(JsonObject.class).fromJson(template);
            helper.assertTrue(json.has("_comment") && json.getAsJsonArray("sources").isEmpty(), "unexpected content in a new file");

            Files.writeString(file, "[]\n");
            helper.assertTrue(SlabSources.readExtraSources(file).isEmpty() && Files.readString(file).equals(template), "[] was not replaced");

            String entries = """
                    { "_comment": "only a comment" },
                    { "_comment": "sand", "source": "a:sand" },
                    { "source": "a:grass", "cover": true, "partner": "a:dirt", "spreads": true, "tool": "shovel", "tills_to": "minecraft:farmland" }
                    """;
            int sources = template.lastIndexOf('[') + 1;
            String[] edited = {
                    template.substring(0, sources) + entries + template.substring(sources),
                    "[" + entries + "]",
                    "// an old comment\n[\n// another\n" + entries + "]"
            };
            for (String text : edited) {
                Files.writeString(file, text);
                List<SlabSource> read = SlabSources.readExtraSources(file);
                helper.assertTrue(read.size() == 2 && read.get(0).source().toString().equals("a:sand") && read.get(1).cover()
                        && read.get(1).spreads() && read.get(1).tool() == SlabSource.Tool.SHOVEL, "wrong entries " + read + " from " + text);
                helper.assertTrue(Files.readString(file).equals(text), "an edited file was changed");
            }
            Files.delete(file);
            Files.delete(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        helper.succeed();
    }
}
