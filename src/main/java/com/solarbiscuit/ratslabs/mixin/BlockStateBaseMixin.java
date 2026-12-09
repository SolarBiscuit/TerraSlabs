package com.solarbiscuit.ratslabs.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.ratslabs.support.SlabSupport;
import com.solarbiscuit.ratslabs.support.SlabSupportState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Slab support hooks. Every one returns at once when the support bits of ratslabs$flags are 0, which they are for every
 * block that cannot sit on or hang from a slab. The same byte also caches whether the state is a bottom or top slab
 * (see SlabSupport).
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin implements SlabSupportState {
    @Unique
    private byte ratslabs$flags;
    @Unique
    private Object ratslabs$shapeCache;

    @Shadow
    protected abstract BlockState asState();

    @Shadow
    public abstract boolean hasOffsetFunction();

    @Override
    public byte ratslabs$flags() {
        return ratslabs$flags;
    }

    @Override
    public void ratslabs$setFlags(byte flags) {
        ratslabs$flags = flags;
    }

    /** True for blocks that never sit on or hang from slabs: the fast path of every hook. */
    @Unique
    private boolean ratslabs$unsupported() {
        return (ratslabs$flags & SlabSupport.SUPPORT_MASK) == 0;
    }

    @Override
    public Object ratslabs$shapeCache() {
        return ratslabs$shapeCache;
    }

    @Override
    public void ratslabs$setShapeCache(Object cache) {
        ratslabs$shapeCache = cache;
    }

    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean ratslabs$canSurvive(boolean survives, LevelReader level, BlockPos pos) {
        if (survives || ratslabs$unsupported()) {
            return survives;
        }
        return SlabSupport.canSurviveOnSlab(asState(), level, pos);
    }

    @ModifyReturnValue(method = "updateShape", at = @At("RETURN"))
    private BlockState ratslabs$updateShape(BlockState result, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (ratslabs$unsupported() || !(result.isAir() || result.getBlock() instanceof LiquidBlock)) {
            return result;
        }
        return SlabSupport.keepOnSlab(asState(), result, direction, neighbor, level, pos);
    }

    /** Drawn half a block lower/higher; vanilla and Sodium-based renderers both read this. */
    @ModifyReturnValue(method = "getOffset", at = @At("RETURN"))
    private Vec3 ratslabs$getOffset(Vec3 offset, BlockGetter level, BlockPos pos) {
        if (ratslabs$unsupported() || (ratslabs$flags & SlabSupport.RAIL) != 0) {
            return offset;
        }
        double dy = SlabSupport.yOffset(asState(), level, pos);
        return dy == 0 ? offset : offset.add(0, dy, 0);
    }

    // Blocks with an offset function (flowers, grass, bamboo...) already move their shapes by getOffset, so only the
    // others are moved here.

    @ModifyReturnValue(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;", at = @At("RETURN"))
    private VoxelShape ratslabs$getShape(VoxelShape shape, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ratslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    @ModifyReturnValue(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;", at = @At("RETURN"))
    private VoxelShape ratslabs$getCollisionShape(VoxelShape shape, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ratslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    /** The two-argument overload reads the cached shape directly instead of calling the three-argument one. */
    @ModifyExpressionValue(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase$Cache;collisionShape:Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape ratslabs$getCachedCollisionShape(VoxelShape shape, BlockGetter level, BlockPos pos) {
        return ratslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    @ModifyReturnValue(method = "getVisualShape", at = @At("RETURN"))
    private VoxelShape ratslabs$getVisualShape(VoxelShape shape, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ratslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    @ModifyReturnValue(method = "getInteractionShape", at = @At("RETURN"))
    private VoxelShape ratslabs$getInteractionShape(VoxelShape shape, BlockGetter level, BlockPos pos) {
        return ratslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }
}
