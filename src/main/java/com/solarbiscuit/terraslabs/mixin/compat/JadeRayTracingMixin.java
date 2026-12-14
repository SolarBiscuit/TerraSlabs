package com.solarbiscuit.terraslabs.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Jade traces its own ray instead of using the crosshair target, so blocks drawn on a slab (seashells, rails...) showed
 * the slab's tooltip. Run its trace through the same slab-aware extension as the crosshair. Not remapped (Jade is not
 * a Minecraft class), so both the production (SRG) and dev names of Level.clip are listed.
 */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.RayTracing", remap = false)
public abstract class JadeRayTracingMixin {
    @WrapOperation(method = "rayTrace", require = 0, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;m_45547_(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;")
    })
    private BlockHitResult terraslabs$clip(Level level, ClipContext context, Operation<BlockHitResult> original) {
        return SlabSupport.extendClip(level, context, original.call(level, context));
    }
}
