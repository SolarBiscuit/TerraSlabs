package com.solarbiscuit.terraslabs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Rails re-check their support on every neighbour update (placing the next rail, a pressure plate...) with a plain
 * "solid top face" test, which a bottom slab fails, so rails on slabs and slopes leading onto slabs were dropped.
 * Accept a bottom slab wherever that test is made (under the rail and beside the high end of a slope). Covers every
 * rail that uses the vanilla neighbour logic, including UtilitiX and Everything Is Copper rails.
 */
@Mixin(BaseRailBlock.class)
public abstract class BaseRailBlockMixin {
    @WrapOperation(method = "shouldBeRemoved", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BaseRailBlock;canSupportRigidBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean terraslabs$slabSupportsRail(BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        return original.call(level, pos) || (SlabSupport.railsOnSlabs() && SlabSupport.isBottomSlab(level.getBlockState(pos)));
    }
}
