package com.solarbiscuit.terraslabs.mixin;

import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Dust beside a slab connects to a power source standing on the slab, which is diagonal to it, so it never hears about
 * that source being placed, removed or switched. Tell it. Only runs when a power source changes (a cached flag).
 */
@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "markAndNotifyBlock", at = @At("TAIL"), remap = false)
    private void terraslabs$notifyDustBesideSlab(BlockPos pos, LevelChunk chunk, BlockState oldState, BlockState newState, int flags, int recursion,
                                               CallbackInfo ci) {
        Level level = (Level) (Object) this;
        if ((flags & 1) == 0 || level.isClientSide || !(oldState.isSignalSource() || newState.isSignalSource())) {
            return;
        }
        BlockPos slab = pos.below();
        if (!SlabSupport.isBottomSlab(level.getBlockState(slab))) {
            return;
        }
        Block source = newState.getBlock();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos dustPos = slab.relative(direction);
            if (!(level.getBlockState(dustPos).getBlock() instanceof RedStoneWireBlock)) {
                continue;
            }
            level.neighborChanged(dustPos, source, pos);
            BlockState dust = level.getBlockState(dustPos);
            BlockState shaped = Block.updateFromNeighbourShapes(dust, level, dustPos);
            if (shaped != dust) {
                level.setBlock(dustPos, shaped, 2);
            }
        }
    }
}
