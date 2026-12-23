package com.solarbiscuit.terraslabs.mixin.compat;

import com.solarbiscuit.terraslabs.client.FenceSlantModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Slants fence rails at slab steps in Sodium forks. The mesher hands every block's model through this context, after
 * any of its own model unwrapping. The mixin plugin skips this for old forks whose context has no localSlice (their
 * fences stay unslanted). Naming the context's WorldSlice instead would make Mixin resolve its optional Fabric interfaces.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderContext", remap = false)
public abstract class SodiumBlockRenderContextMixin {
    @Shadow
    public abstract BlockAndTintGetter localSlice();

    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true, require = 0)
    private BakedModel terraslabs$slantFence(BakedModel model, BlockPos pos, BlockPos origin, BlockState state) {
        return FenceSlantModel.wrap(model, state, localSlice(), pos);
    }
}
