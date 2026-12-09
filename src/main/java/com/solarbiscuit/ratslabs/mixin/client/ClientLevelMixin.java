package com.solarbiscuit.ratslabs.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.solarbiscuit.ratslabs.support.SlabSupport;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Moves the ambient particles (flames, smoke, spores...) of lowered or raised blocks with them. Works for any block,
 * since the offset is applied to whatever particles its animateTick spawns.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Unique
    private double ratslabs$particleDy;

    @WrapOperation(method = "doAnimateTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void ratslabs$animateTick(Block block, BlockState state, Level level, BlockPos pos, RandomSource random, Operation<Void> original) {
        if (SlabSupport.kind(state) == 0) {
            original.call(block, state, level, pos, random);
            return;
        }
        ratslabs$particleDy = SlabSupport.yOffset(state, level, pos);
        try {
            original.call(block, state, level, pos, random);
        } finally {
            ratslabs$particleDy = 0;
        }
    }

    @ModifyVariable(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private double ratslabs$addParticle(double y) {
        return y + ratslabs$particleDy;
    }

    @ModifyVariable(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private double ratslabs$addForcedParticle(double y) {
        return y + ratslabs$particleDy;
    }

    @ModifyVariable(method = "addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private double ratslabs$addAlwaysVisibleParticle(double y) {
        return y + ratslabs$particleDy;
    }

    @ModifyVariable(method = "addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private double ratslabs$addForcedAlwaysVisibleParticle(double y) {
        return y + ratslabs$particleDy;
    }
}
