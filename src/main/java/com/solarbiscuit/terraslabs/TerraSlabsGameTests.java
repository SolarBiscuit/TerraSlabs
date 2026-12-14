package com.solarbiscuit.terraslabs;

import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.legacy.LegacyIds;
import com.solarbiscuit.terraslabs.mixed.MixedSlabBlockEntity;
import com.solarbiscuit.terraslabs.pack.GeneratedContent;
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
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
}
