package com.solarbiscuit.terraslabs.slab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.FarmlandWaterManager;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * A bottom-only farmland slab, made by hoeing a grass or dirt slab. Hydrates and dries like farmland, holds crops
 * (drawn half a block lower by the slab support layer) and turns back into the dirt slab when trampled or dry.
 */
public class FarmlandSlabBlock extends TerrainSlabBlock {
    public static final IntegerProperty MOISTURE = FarmBlock.MOISTURE;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 7, 16);

    /** The dirt slab this turns back into, resolved once all slabs are registered (null if there is none). */
    @Nullable
    private BlockState reverted;

    public FarmlandSlabBlock(SlabSource source, Block sourceBlock, Properties properties) {
        super(source, sourceBlock, properties);
        registerDefaultState(defaultBlockState().setValue(MOISTURE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MOISTURE);
    }

    @Override
    public BlockState sourceState(BlockState slabState) {
        BlockState farmland = sourceBlock.defaultBlockState();
        return farmland.hasProperty(MOISTURE) ? farmland.setValue(MOISTURE, slabState.getValue(MOISTURE)) : farmland;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState();
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return false;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return false;
    }

    @Override
    void resolvePartner() {
        Block dirt = source.partner() == null ? null : ForgeRegistries.BLOCKS.getValue(source.partner());
        TerrainSlabBlock slab = dirt == null ? null : SlabSources.slabFor(dirt);
        reverted = slab == null ? null : slab.defaultBlockState().setValue(TYPE, SlabType.BOTTOM);
    }

    @Nullable
    private BlockState revertedState() {
        return reverted;
    }

    private void turnToDirt(@Nullable Entity entity, BlockState state, Level level, BlockPos pos) {
        BlockState dirt = revertedState();
        if (dirt == null) {
            return;
        }
        level.setBlockAndUpdate(pos, pushEntitiesUp(state, dirt, level, pos));
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(entity, dirt));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.UP && !canSurvive(state, level, pos)) {
            level.scheduleTick(pos, this, 1);
        }
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return state;
    }

    /** Like farmland: a solid block above turns it back into dirt. */
    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockState above = level.getBlockState(pos.above());
        return !above.isSolid() || above.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock
                || above.getBlock() instanceof net.minecraft.world.level.block.piston.MovingPistonBlock;
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.canSurvive(level, pos)) {
            turnToDirt(null, state, level, pos);
        }
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int moisture = state.getValue(MOISTURE);
        if (!isNearWater(level, pos) && !level.isRainingAt(pos.above())) {
            if (moisture > 0) {
                level.setBlock(pos, state.setValue(MOISTURE, moisture - 1), 2);
            } else if (!holdsPlant(level, pos, state)) {
                turnToDirt(null, state, level, pos);
            }
        } else if (moisture < 7) {
            level.setBlock(pos, state.setValue(MOISTURE, 7), 2);
        }
    }

    private static boolean holdsPlant(BlockGetter level, BlockPos pos, BlockState state) {
        BlockState plant = level.getBlockState(pos.above());
        return plant.getBlock() instanceof IPlantable plantable && state.canSustainPlant(level, pos, Direction.UP, plantable);
    }

    private static boolean isNearWater(LevelReader level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 1, 4))) {
            if (state.canBeHydrated(level, pos, level.getFluidState(near), near)) {
                return true;
            }
        }
        return FarmlandWaterManager.hasBlockWaterTicket(level, pos);
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        BlockState dirt = revertedState();
        if (!level.isClientSide && dirt != null && ForgeHooks.onFarmlandTrample(level, pos, dirt, fallDistance, entity)) {
            turnToDirt(entity, state, level, pos);
        }
        super.fallOn(level, state, pos, entity, fallDistance);
    }

    /** Crops and other farmland plants grow here as on the full farmland block (same moisture). */
    @Override
    public boolean canSustainPlant(BlockState state, BlockGetter level, BlockPos pos, Direction facing, IPlantable plantable) {
        return sourceState(state).canSustainPlant(level, pos, facing, plantable);
    }

    @Override
    public boolean isFertile(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(MOISTURE) > 0;
    }
}
