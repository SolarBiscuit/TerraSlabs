package com.solarbiscuit.ratslabs.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.ratslabs.support.SlabSupport;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class EntityMixin {
    /** Lets the player target the part of a lowered torch or lantern that sits inside the slab's cell. */
    @ModifyReturnValue(method = "pick", at = @At("RETURN"))
    private HitResult ratslabs$pick(HitResult result, double distance, float partialTicks, boolean fluids) {
        return SlabSupport.extendPick((Entity) (Object) this, result, distance, partialTicks);
    }
}
