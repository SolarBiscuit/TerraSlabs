package com.solarbiscuit.terraslabs.slab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

/** Cover slab whose source has a snowy look (grass, podzol, mycelium). */
public class SnowyCoverSlabBlock extends CoverSlabBlock {
    public static final BooleanProperty SNOWY = BlockStateProperties.SNOWY;

    public SnowyCoverSlabBlock(SlabSource source, Block sourceBlock, Properties properties) {
        super(source, sourceBlock, properties);
        registerDefaultState(defaultBlockState().setValue(SNOWY, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SNOWY);
    }

    @Override
    public BlockState sourceState(BlockState slabState) {
        return sourceBlock.defaultBlockState().setValue(SNOWY, slabState.getValue(SNOWY));
    }

    @Override
    BlockState copyShape(BlockState from) {
        BlockState state = super.copyShape(from);
        return from.hasProperty(SNOWY) ? state.setValue(SNOWY, from.getValue(SNOWY)) : state;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null) {
            return null;
        }
        return state.setValue(SNOWY, context.getLevel().getBlockState(context.getClickedPos().above()).is(BlockTags.SNOW));
    }

    /** Snow above sets the look; worldgen's cold-biome look is kept until something other than air ends up above. */
    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        BlockState updated = super.updateShape(state, direction, neighbor, level, pos, neighborPos);
        if (direction == Direction.UP && updated.is(this)) {
            boolean snowy = neighbor.is(BlockTags.SNOW) || (neighbor.isAir() && updated.getValue(SNOWY));
            return updated.setValue(SNOWY, snowy);
        }
        return updated;
    }
}
