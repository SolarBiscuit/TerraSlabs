package com.solarbiscuit.terraslabs.mixin.compat;

import alternate.current.wire.WireNode;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Alternate Current only takes power from a wire's direct neighbours. Add power sources (lever, button, repeater,
 * crank, redstone block...) standing on a slab beside the wire, which the dust climbs the slab's side to reach.
 */
@Pseudo
@Mixin(targets = "alternate.current.wire.WireHandler", remap = false)
public abstract class AlternateCurrentWireHandlerMixin {
    @Shadow(remap = false)
    @Final
    private ServerLevel level;

    @ModifyReturnValue(method = "getExternalPower", remap = false, at = @At("RETURN"))
    private int terraslabs$powerFromSlabTop(int power, WireNode wire) {
        if (power >= 15) {
            return power;
        }
        BlockPos pos = ((AlternateCurrentNodeAccessor) (Object) wire).terraslabs$pos();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(direction);
            if (!SlabSupport.isBottomSlab(level.getBlockState(side))) {
                continue;
            }
            BlockPos onSlab = side.above();
            BlockState source = level.getBlockState(onSlab);
            // Dust on the slab is a wire connection (with the usual loss of one level), not an external source;
            // counting it here too would let two dusts hold each other powered after the source turns off.
            if (source.isSignalSource() && !source.is(Blocks.REDSTONE_WIRE)) {
                power = Math.max(power, source.getSignal(level, onSlab, direction));
                if (power >= 15) {
                    return 15;
                }
            }
        }
        return power;
    }
}
