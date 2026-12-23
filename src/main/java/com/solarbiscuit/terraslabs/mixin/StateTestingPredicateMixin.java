package com.solarbiscuit.terraslabs.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import com.solarbiscuit.terraslabs.world.TerrainSlabMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.StateTestingPredicate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Feature placement checks such as {"type": "matching_block_tag", "tag": "minecraft:dirt", "offset": [0, -1, 0]}
 * (Farmer's Delight wild crops, vanilla berry bushes, many modded plants) look at the block under the plant. On a
 * terrain slab they would fail, so the check is asked again for the full block the slab stands for. Only false results
 * one block down onto a bottom slab are retried; every other test is untouched. SimpleBlockFeatureMixin keeps blocks
 * that would float (pumpkins...) off the slab.
 */
@Mixin(StateTestingPredicate.class)
public abstract class StateTestingPredicateMixin {
    @Shadow
    @Final
    protected Vec3i offset;

    @Shadow
    protected abstract boolean test(BlockState state);

    @ModifyReturnValue(method = "test(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/core/BlockPos;)Z", at = @At("RETURN"))
    private boolean terraslabs$slabStandsForFullBlock(boolean result, WorldGenLevel level, BlockPos pos) {
        if (result || offset.getY() != -1) {
            return result;
        }
        BlockState below = level.getBlockState(pos.offset(offset));
        if (!SlabSupport.isBottomSlab(below) || !TerrainSlabMap.get().settings().vegetationOnSlabs()) {
            return false;
        }
        return test(SlabSupport.fullEquivalent(below));
    }
}
