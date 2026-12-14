package com.solarbiscuit.terraslabs.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Block-entity renderers (chests, lectern books, Supplementaries' wind vane...) draw themselves, not through the block
 * model, so they get the same half-block offset as the block here.
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @WrapOperation(method = "setupAndRender", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V"))
    private static <T extends BlockEntity> void terraslabs$offset(BlockEntityRenderer<T> renderer, T entity, float partialTick, PoseStack poseStack,
                                                               MultiBufferSource buffers, int light, int overlay, Operation<Void> original) {
        BlockState state = entity.getBlockState();
        double dy = SlabSupport.kind(state) == 0 || entity.getLevel() == null ? 0 : SlabSupport.yOffset(state, entity.getLevel(), entity.getBlockPos());
        if (dy == 0) {
            original.call(renderer, entity, partialTick, poseStack, buffers, light, overlay);
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0, dy, 0);
        try {
            original.call(renderer, entity, partialTick, poseStack, buffers, light, overlay);
        } finally {
            poseStack.popPose();
        }
    }
}
