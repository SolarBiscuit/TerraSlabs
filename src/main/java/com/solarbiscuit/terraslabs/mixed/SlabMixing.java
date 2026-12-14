package com.solarbiscuit.terraslabs.mixed;

import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Placing a slab into the free half of a single slab of a different kind makes a mixed slab. */
public final class SlabMixing {
    private SlabMixing() {
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof BlockItem item) || !TerraSlabsConfig.getOr(TerraSlabsConfig.ALLOW_MIXING::get, true)) {
            return;
        }
        Block placed = item.getBlock();
        if (!isPlainSlab(placed.defaultBlockState())) {
            return;
        }
        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockHitResult hit = event.getHitVec();
        BlockPos target = findTarget(level, hit, placed);
        if (target == null || !player.mayUseItemAt(target, hit.getDirection(), stack) || !level.mayInteract(player, target)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        BlockState existing = level.getBlockState(target);
        boolean existingIsBottom = existing.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM;
        BlockState added = single(placed.defaultBlockState(), existingIsBottom ? SlabType.TOP : SlabType.BOTTOM);
        BlockState bottom = existingIsBottom ? single(existing, SlabType.BOTTOM) : added;
        BlockState top = existingIsBottom ? added : single(existing, SlabType.TOP);

        Block mixed = bottom.canOcclude() && top.canOcclude() ? TerraSlabs.MIXED_SLAB.get() : TerraSlabs.MIXED_SLAB_TRANSLUCENT.get();
        BlockState mixedState = mixed.defaultBlockState().setValue(MixedSlabBlock.LIGHT,
                Math.max(bottom.getLightEmission(level, target), top.getLightEmission(level, target)));
        if (level.isClientSide) {
            // Predict the result: placing the block and filling its halves in the same frame means the chunk is never
            // rebuilt with an empty mixed slab (which showed as a see-through hole until the server's data arrived).
            level.setBlock(target, mixedState, 11);
            if (level.getBlockEntity(target) instanceof MixedSlabBlockEntity be) {
                be.setHalves(bottom, top);
            }
            return;
        }
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, target);
        level.setBlock(target, mixedState, 2);
        if (level.getBlockEntity(target) instanceof MixedSlabBlockEntity be) {
            be.setHalves(bottom, top);
        }
        if (ForgeEventFactory.onBlockPlace(player, snapshot, hit.getDirection())) {
            snapshot.restore(true, false);
            return;
        }
        level.sendBlockUpdated(target, existing, mixedState, 3);
        level.blockUpdated(target, mixed);
        SoundType sound = added.getSoundType(level, target, player);
        level.playSound(null, target, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        level.gameEvent(GameEvent.BLOCK_PLACE, target, GameEvent.Context.of(player, mixedState));
        if (player instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.PLACED_BLOCK.trigger(serverPlayer, target, stack);
        }
        player.awardStat(Stats.ITEM_USED.get(item));
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    /** The single slab whose free half the click points into, if it is a different kind of slab. */
    private static BlockPos findTarget(Level level, BlockHitResult hit, Block placed) {
        BlockPos clicked = hit.getBlockPos();
        Direction face = hit.getDirection();
        BlockState state = level.getBlockState(clicked);
        if (isSingle(state) && !state.is(placed)) {
            SlabType type = state.getValue(BlockStateProperties.SLAB_TYPE);
            if ((type == SlabType.BOTTOM && face == Direction.UP) || (type == SlabType.TOP && face == Direction.DOWN)) {
                return clicked;
            }
        }
        BlockPos next = clicked.relative(face);
        BlockState nextState = level.getBlockState(next);
        if (isSingle(nextState) && !nextState.is(placed)) {
            return next;
        }
        return null;
    }

    private static boolean isPlainSlab(BlockState state) {
        return state.hasProperty(BlockStateProperties.SLAB_TYPE) && !state.hasBlockEntity()
                && !(state.getBlock() instanceof com.solarbiscuit.terraslabs.slab.FarmlandSlabBlock);
    }

    private static boolean isSingle(BlockState state) {
        return isPlainSlab(state) && state.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE;
    }

    private static BlockState single(BlockState state, SlabType type) {
        state = state.setValue(BlockStateProperties.SLAB_TYPE, type);
        return state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false) : state;
    }
}
