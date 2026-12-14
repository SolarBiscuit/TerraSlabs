package com.solarbiscuit.terraslabs.mixin.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Alternate Current's per-position node; its block state and position are package-private. */
@Pseudo
@Mixin(targets = "alternate.current.wire.Node", remap = false)
public interface AlternateCurrentNodeAccessor {
    @Accessor(value = "state", remap = false)
    BlockState terraslabs$state();

    @Accessor(value = "pos", remap = false)
    BlockPos terraslabs$pos();
}
