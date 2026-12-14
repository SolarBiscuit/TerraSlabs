package com.solarbiscuit.terraslabs.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Redstone on bottom slabs. Dust sits on a slab like on a full block, and dust next to a slab connects to (and is
 * powered by) dust on top of that slab, the same way it connects up a full block step.
 */
@Mixin(RedStoneWireBlock.class)
public abstract class RedStoneWireBlockMixin {
    /** Used both for "can dust sit here" and for "does dust climb onto this neighbour". */
    @ModifyReturnValue(method = "canSurviveOn", at = @At("RETURN"))
    private boolean terraslabs$canSurviveOnSlab(boolean result, BlockGetter level, BlockPos pos, BlockState state) {
        return result || SlabSupport.isBottomSlab(state);
    }

    /**
     * Dust beside a slab also connects to a redstone component standing on the slab (repeater, comparator, lever,
     * crank, redstone block...), drawn climbing the slab's side by RedstoneStepModel.
     */
    @ModifyReturnValue(method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
            at = @At("RETURN"))
    private RedstoneSide terraslabs$connectToSlabTop(RedstoneSide side, BlockGetter level, BlockPos pos, Direction direction, boolean canClimb) {
        if (side != RedstoneSide.NONE) {
            return side;
        }
        BlockPos beside = pos.relative(direction);
        if (!SlabSupport.isBottomSlab(level.getBlockState(beside))) {
            return side;
        }
        BlockPos onSlab = beside.above();
        return level.getBlockState(onSlab).canRedstoneConnectTo(level, onSlab, direction) ? RedstoneSide.SIDE : side;
    }

    /**
     * Vanilla only looks for dust above a neighbour that conducts power; a slab doesn't, so check it here, along with
     * any other power source standing on the slab.
     */
    @ModifyReturnValue(method = "calculateTargetStrength", at = @At("RETURN"))
    private int terraslabs$powerFromSlabTop(int strength, Level level, BlockPos pos) {
        if (strength >= 15) {
            return strength;
        }
        RedStoneWireBlock wire = (RedStoneWireBlock) (Object) this;
        int best = strength;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(direction);
            if (!SlabSupport.isBottomSlab(level.getBlockState(side))) {
                continue;
            }
            BlockPos onSlab = side.above();
            BlockState above = level.getBlockState(onSlab);
            if (above.is(wire)) {
                best = Math.max(best, above.getValue(RedStoneWireBlock.POWER) - 1);
            } else if (above.isSignalSource()) {
                best = Math.max(best, above.getSignal(level, onSlab, direction));
            }
        }
        return best;
    }
}
