package com.solarbiscuit.terraslabs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import com.solarbiscuit.terraslabs.world.TerrainSlabMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * simple_block places most generated plants. On a bottom slab only blocks that are drawn lowered onto it may be placed
 * (flowers, grass, crops...); anything else (pumpkins, melons, modded rocks) would float half a block above the slab.
 * With worldgen.vegetationOnSlabs off, nothing is placed on a bottom slab.
 */
@Mixin(SimpleBlockFeature.class)
public abstract class SimpleBlockFeatureMixin {
    @WrapOperation(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;canSurvive(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean terraslabs$noFloatingBlocks(BlockState state, LevelReader level, BlockPos pos, Operation<Boolean> original) {
        if (!original.call(state, level, pos)) {
            return false;
        }
        if (!SlabSupport.isBottomSlab(level.getBlockState(pos.below()))) {
            return true;
        }
        return (SlabSupport.kind(state) & SlabSupport.LOWER) != 0 && TerrainSlabMap.get().settings().vegetationOnSlabs();
    }
}
