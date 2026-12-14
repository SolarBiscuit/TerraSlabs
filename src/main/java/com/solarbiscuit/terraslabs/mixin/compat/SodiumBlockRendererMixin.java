package com.solarbiscuit.terraslabs.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sodium forks (Xenon, Embeddium) only ask for a block's offset when it has an offset function. Lowered torches and
 * lanterns have none, so report one for them; the offset itself comes from BlockStateBaseMixin. Not remapped (the
 * target is not a Minecraft class), so the production (SRG) and dev names are both listed and whichever exists is used.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class SodiumBlockRendererMixin {
    @WrapOperation(method = "renderModel", require = 0, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;m_271730_()Z"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;hasOffsetFunction()Z")
    })
    private boolean terraslabs$hasOffset(BlockState state, Operation<Boolean> original) {
        byte kind = SlabSupport.kind(state);
        return original.call(state) || (kind != 0 && (kind & SlabSupport.RAIL) == 0);
    }
}
