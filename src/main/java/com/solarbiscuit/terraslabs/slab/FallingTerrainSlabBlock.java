package com.solarbiscuit.terraslabs.slab;

import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Sand, gravel and other falling blocks: the slab falls like the full block (a top slab falls as a bottom slab). */
public class FallingTerrainSlabBlock extends TerrainSlabBlock implements Fallable {
    public FallingTerrainSlabBlock(SlabSource source, Block sourceBlock, Properties properties) {
        super(source, sourceBlock, properties);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        level.scheduleTick(pos, this, 2);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        level.scheduleTick(pos, this, 2);
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!TerraSlabsConfig.getOr(TerraSlabsConfig.GRAVITY_SLABS::get, true)
                || !FallingBlock.isFree(level.getBlockState(pos.below())) || pos.getY() < level.getMinBuildHeight()) {
            return;
        }
        if (state.getValue(TYPE) == SlabType.TOP) {
            state = state.setValue(TYPE, SlabType.BOTTOM);
        }
        FallingBlockEntity.fall(level, pos, state);
    }
}
