package com.solarbiscuit.terraslabs.mixed;

import com.solarbiscuit.terraslabs.breaking.HalfBreaking;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Two different single slabs in one block. Mining speed, sounds and drops follow the half being looked at; light is
 * a block state property (the brighter half's), so light engines see it like any other block.
 */
public class MixedSlabBlock extends Block implements EntityBlock {
    public static final IntegerProperty LIGHT = IntegerProperty.create("light", 0, 15);

    public MixedSlabBlock(Properties properties) {
        super(properties.lightLevel(state -> state.getValue(LIGHT)).pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(LIGHT, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MixedSlabBlockEntity(pos, state);
    }

    @Nullable
    static MixedSlabBlockEntity entity(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MixedSlabBlockEntity be ? be : null;
    }

    private static BlockState half(BlockGetter level, BlockPos pos, boolean top) {
        MixedSlabBlockEntity be = entity(level, pos);
        return be == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : be.half(top);
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockState half = half(level, pos, HalfBreaking.targetsTop(player, pos));
        return half.isAir() ? super.getDestroyProgress(state, player, level, pos) : half.getDestroyProgress(player, level, pos);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        MixedSlabBlockEntity be = entity(level, pos);
        if (be == null || !HalfBreaking.modeAllows(player)) {
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        boolean top = HalfBreaking.targetsTop(player, pos);
        BlockState broken = be.half(top);
        BlockState remaining = be.half(!top);
        if (!level.isClientSide && !player.isCreative() && player.hasCorrectToolForDrops(broken)) {
            Block.dropResources(broken, level, pos, null, player, player.getMainHandItem());
        }
        level.setBlock(pos, remaining, level.isClientSide ? 11 : 3);
        return false;
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (!(be instanceof MixedSlabBlockEntity mixed)) {
            return List.of();
        }
        List<ItemStack> drops = new ArrayList<>();
        BlockState bottom = mixed.bottom();
        BlockState top = mixed.top();
        if (!bottom.isAir()) {
            drops.addAll(bottom.getDrops(params));
        }
        if (!top.isAir()) {
            drops.addAll(top.getDrops(params));
        }
        return drops;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        BlockState half = half(level, pos, target.getLocation().y - pos.getY() > 0.5);
        return half.isAir() ? ItemStack.EMPTY : half.getCloneItemStack(target, level, pos, player);
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        BlockState bottom = half(level, pos, false);
        return bottom.isAir() ? super.getSoundType(state, level, pos, entity) : bottom.getSoundType(level, pos, entity);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        MixedSlabBlockEntity be = entity(level, pos);
        if (be == null) {
            return super.getExplosionResistance(state, level, pos, explosion);
        }
        return Math.max(be.bottom().getExplosionResistance(level, pos, explosion), be.top().getExplosionResistance(level, pos, explosion));
    }
}
