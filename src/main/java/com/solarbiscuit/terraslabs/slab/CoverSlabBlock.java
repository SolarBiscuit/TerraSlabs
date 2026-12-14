package com.solarbiscuit.terraslabs.slab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;


/**
 * Grass-like slab (grass, mycelium, podzol, nylium, Aether grass, deepturf...). Turns into its partner's slab when
 * covered, spreads onto the partner block and the partner's slab, and drops the partner's slab without Silk Touch.
 */
public class CoverSlabBlock extends TerrainSlabBlock {
    @Nullable
    private Block partnerBlock;
    @Nullable
    private TerrainSlabBlock partnerSlab;

    public CoverSlabBlock(SlabSource source, Block sourceBlock, Properties properties) {
        super(source, sourceBlock, properties);
    }

    public boolean spreads() {
        return source.spreads() && partnerBlock != null;
    }

    @Override
    void resolvePartner() {
        if (source.partner() == null || !ForgeRegistries.BLOCKS.containsKey(source.partner())) {
            return;
        }
        partnerBlock = ForgeRegistries.BLOCKS.getValue(source.partner());
        partnerSlab = SlabSources.slabFor(partnerBlock);
        if (partnerSlab != null && source.spreads()) {
            partnerSlab.addSpreadFrom(this);
        }
    }

    /** This slab with the type and waterlogging of another slab state. */
    BlockState copyShape(BlockState from) {
        return defaultBlockState().setValue(TYPE, from.getValue(TYPE)).setValue(WATERLOGGED, from.getValue(WATERLOGGED));
    }

    /** Vanilla's grass rule; a bottom slab's top face is never touched by the block above, so it only fails when waterlogged. */
    static boolean canStayCovered(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(WATERLOGGED)) {
            return false;
        }
        if (state.getValue(TYPE) == SlabType.BOTTOM) {
            return true;
        }
        BlockPos abovePos = pos.above();
        BlockState above = level.getBlockState(abovePos);
        if (above.is(Blocks.SNOW) && above.getValue(SnowLayerBlock.LAYERS) == 1) {
            return true;
        }
        if (above.getFluidState().getAmount() == 8) {
            return false;
        }
        int light = LightEngine.getLightBlockInto(level, state, pos, above, abovePos, Direction.UP, above.getLightBlock(level, abovePos));
        return light < level.getMaxLightLevel();
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!canStayCovered(state, level, pos)) {
            if (partnerSlab != null && level.isAreaLoaded(pos, 1)) {
                level.setBlockAndUpdate(pos, partnerSlab.defaultBlockState().setValue(TYPE, state.getValue(TYPE))
                        .setValue(WATERLOGGED, state.getValue(WATERLOGGED)));
            }
            return;
        }
        if (!spreads() || !level.isAreaLoaded(pos, 3) || level.getMaxLocalRawBrightness(pos.above()) < 9) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            BlockPos target = pos.offset(random.nextInt(3) - 1, random.nextInt(5) - 3, random.nextInt(3) - 1);
            BlockState targetState = level.getBlockState(target);
            if (targetState.is(partnerBlock)) {
                BlockState grass = sourceBlock.defaultBlockState();
                if (canStayCovered(defaultBlockState().setValue(TYPE, SlabType.DOUBLE), level, target)
                        && !level.getFluidState(target.above()).is(FluidTags.WATER)) {
                    if (grass.hasProperty(BlockStateProperties.SNOWY)) {
                        grass = grass.setValue(BlockStateProperties.SNOWY, level.getBlockState(target.above()).is(Blocks.SNOW));
                    }
                    level.setBlockAndUpdate(target, grass);
                }
            } else if (partnerSlab != null && targetState.is(partnerSlab)) {
                BlockState grown = copyShape(targetState);
                if (canStayCovered(grown, level, target)) {
                    level.setBlockAndUpdate(target, grown);
                }
            }
        }
    }
}
