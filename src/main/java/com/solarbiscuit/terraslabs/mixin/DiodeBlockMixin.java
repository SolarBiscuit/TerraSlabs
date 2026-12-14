package com.solarbiscuit.terraslabs.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A repeater or comparator standing on a slab also takes input from dust on the ground just behind it, the dust that
 * climbs the slab's side to it.
 */
@Mixin(DiodeBlock.class)
public abstract class DiodeBlockMixin {
    @ModifyReturnValue(method = "getInputSignal", at = @At("RETURN"))
    private int terraslabs$inputFromBelowSlab(int signal, Level level, BlockPos pos, BlockState state) {
        if (signal >= 15 || !SlabSupport.isBottomSlab(level.getBlockState(pos.below()))) {
            return signal;
        }
        Direction behind = state.getValue(DiodeBlock.FACING);
        BlockPos input = pos.relative(behind);
        if (level.getBlockState(input).isRedstoneConductor(level, input)) {
            return signal;
        }
        BlockState dust = level.getBlockState(input.below());
        return dust.getBlock() instanceof RedStoneWireBlock ? Math.max(signal, dust.getValue(RedStoneWireBlock.POWER)) : signal;
    }
}
