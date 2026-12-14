package com.solarbiscuit.terraslabs.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.terraslabs.support.RailRamp;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Minecarts keep vanilla track physics; on slab rails and the half-slopes leading to them they are only drawn lower
 * (getPosOffs is used by MinecartRenderer alone, for position and pitch) and seat their riders lower.
 */
@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartMixin {
    /**
     * The rail a cart rides is looked up at its feet (or one below). Coming off a rail that cannot slope onto a slab rail
     * the cell at its feet is the slab, so look one higher; moveAlongTrack then puts the cart on that rail.
     */
    @ModifyExpressionValue(method = "tick", at = @At(value = "NEW", target = "(III)Lnet/minecraft/core/BlockPos;", ordinal = 1))
    private BlockPos terraslabs$stepOntoSlabRail(BlockPos pos) {
        return RailRamp.stepUp(((AbstractMinecart) (Object) this).level(), pos);
    }

    @ModifyReturnValue(method = "getPosOffs", at = @At("RETURN"))
    private Vec3 terraslabs$drawOnRamp(Vec3 pos) {
        if (pos == null) {
            return null;
        }
        double dy = RailRamp.visualDy(((AbstractMinecart) (Object) this).level(), pos.x, pos.y, pos.z);
        return dy == 0 ? pos : pos.add(0, dy, 0);
    }

    @ModifyReturnValue(method = "getPassengersRidingOffset", at = @At("RETURN"))
    private double terraslabs$seatOnRamp(double offset) {
        AbstractMinecart cart = (AbstractMinecart) (Object) this;
        return offset + RailRamp.visualDy(cart.level(), cart.getX(), cart.getY(), cart.getZ());
    }
}
