package com.solarbiscuit.terraslabs.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import com.solarbiscuit.terraslabs.support.SlabSupportState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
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
 * Slab support hooks. Every one returns at once when the support bits of terraslabs$flags are 0, which they are for every
 * block that cannot sit on or hang from a slab. The same byte also caches whether the state is a bottom or top slab
 * (see SlabSupport).
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin implements SlabSupportState {
    @Unique
    private byte terraslabs$flags;
    @Unique
    private Object terraslabs$shapeCache;

    @Shadow
    protected abstract BlockState asState();

    @Shadow
    public abstract boolean hasOffsetFunction();

    @Override
    public byte terraslabs$flags() {
        return terraslabs$flags;
    }

    @Override
    public void terraslabs$setFlags(byte flags) {
        terraslabs$flags = flags;
    }

    /** True for blocks that never sit on or hang from slabs: the fast path of every hook. */
    @Unique
    private boolean terraslabs$unsupported() {
        return (terraslabs$flags & SlabSupport.SUPPORT_MASK) == 0;
    }

    @Override
    public Object terraslabs$shapeCache() {
        return terraslabs$shapeCache;
    }

    @Override
    public void terraslabs$setShapeCache(Object cache) {
        terraslabs$shapeCache = cache;
    }

    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean terraslabs$canSurvive(boolean survives, LevelReader level, BlockPos pos) {
        if (survives || terraslabs$unsupported()) {
            return survives;
        }
        return SlabSupport.canSurviveOnSlab(asState(), level, pos);
    }

    /** Opens a survival guard (see SlabSupport#refuseRemoval) for blocks that check canSurvive from neighborChanged. */
    @WrapMethod(method = "neighborChanged")
    private void terraslabs$guardNeighborChanged(Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving, Operation<Void> original) {
        if (terraslabs$unsupported()) {
            original.call(level, pos, block, fromPos, moving);
            return;
        }
        BlockPos previous = SlabSupport.guardBegin(pos);
        try {
            original.call(level, pos, block, fromPos, moving);
        } finally {
            SlabSupport.guardEnd(previous);
        }
    }

    /** The same for blocks that check canSurvive in a scheduled tick. */
    @WrapMethod(method = "tick")
    private void terraslabs$guardTick(ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
        if (terraslabs$unsupported()) {
            original.call(level, pos, random);
            return;
        }
        BlockPos previous = SlabSupport.guardBegin(pos);
        try {
            original.call(level, pos, random);
        } finally {
            SlabSupport.guardEnd(previous);
        }
    }

    @ModifyReturnValue(method = "updateShape", at = @At("RETURN"))
    private BlockState terraslabs$updateShape(BlockState result, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (terraslabs$unsupported()) {
            return result;
        }
        return SlabSupport.afterUpdateShape(asState(), result, direction, neighbor, level, pos);
    }

    /** Drawn half a block lower/higher; vanilla and Sodium-based renderers both read this. */
    @ModifyReturnValue(method = "getOffset", at = @At("RETURN"))
    private Vec3 terraslabs$getOffset(Vec3 offset, BlockGetter level, BlockPos pos) {
        if (terraslabs$unsupported() || (terraslabs$flags & SlabSupport.RAIL) != 0) {
            return offset;
        }
        double dy = SlabSupport.yOffset(asState(), level, pos);
        return dy == 0 ? offset : offset.add(0, dy, 0);
    }

    // Blocks with an offset function (flowers, grass, bamboo...) already move their shapes by getOffset, so only the
    // others are moved here.

    @ModifyReturnValue(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;", at = @At("RETURN"))
    private VoxelShape terraslabs$getShape(VoxelShape shape, BlockGetter level, BlockPos pos, CollisionContext context) {
        return terraslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    @ModifyReturnValue(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;", at = @At("RETURN"))
    private VoxelShape terraslabs$getCollisionShape(VoxelShape shape, BlockGetter level, BlockPos pos, CollisionContext context) {
        return terraslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    /** The two-argument overload reads the cached shape directly instead of calling the three-argument one. */
    @ModifyExpressionValue(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase$Cache;collisionShape:Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape terraslabs$getCachedCollisionShape(VoxelShape shape, BlockGetter level, BlockPos pos) {
        return terraslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    @ModifyReturnValue(method = "getVisualShape", at = @At("RETURN"))
    private VoxelShape terraslabs$getVisualShape(VoxelShape shape, BlockGetter level, BlockPos pos, CollisionContext context) {
        return terraslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }

    @ModifyReturnValue(method = "getInteractionShape", at = @At("RETURN"))
    private VoxelShape terraslabs$getInteractionShape(VoxelShape shape, BlockGetter level, BlockPos pos) {
        return terraslabs$unsupported() || hasOffsetFunction() ? shape : SlabSupport.offsetShape(asState(), shape, level, pos);
    }
}
