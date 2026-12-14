package com.solarbiscuit.terraslabs.breaking;

import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import com.solarbiscuit.terraslabs.mixed.MixedSlabBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Breaking a double slab removes only the half being looked at (KleeSlabs' job, now including mixed slabs). Mixed
 * slabs are handled by MixedSlabBlock itself so the client predicts the result; same-kind double slabs, vanilla or
 * modded, horizontal or vertical (Quark), are handled here on the server.
 */
public final class HalfBreaking {
    private HalfBreaking() {
    }

    private record Split(BlockState broken, BlockState remaining) {
    }

    public static boolean modeAllows(Player player) {
        if (player instanceof FakePlayer) {
            return false;
        }
        return switch (TerraSlabsConfig.getOr(TerraSlabsConfig.HALF_BREAK_MODE::get, TerraSlabsConfig.HalfBreakMode.ALWAYS)) {
            case ALWAYS -> true;
            case ONLY_WHEN_SNEAKING -> player.isShiftKeyDown();
            case ONLY_WHEN_NOT_SNEAKING -> !player.isShiftKeyDown();
            case NEVER -> false;
        };
    }

    @Nullable
    public static BlockHitResult lookedAt(Player player, BlockPos pos) {
        HitResult hit = player.pick(player.getBlockReach(), 1.0F, false);
        return hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos) ? blockHit : null;
    }

    public static boolean targetsTop(Player player, BlockPos pos) {
        BlockHitResult hit = lookedAt(player, pos);
        if (hit == null) {
            return false;
        }
        if (hit.getDirection() == Direction.UP || hit.getDirection() == Direction.DOWN) {
            return hit.getDirection() == Direction.UP;
        }
        return hit.getLocation().y - pos.getY() > 0.5;
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (!(event.getLevel() instanceof Level level) || level.isClientSide || player == null || !modeAllows(player)) {
            return;
        }
        BlockState state = event.getState();
        if (state.getBlock() instanceof MixedSlabBlock) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockHitResult hit = lookedAt(player, pos);
        if (hit == null) {
            return;
        }
        Split split = split(state, hit, pos);
        if (split == null) {
            return;
        }
        if (!player.isCreative()) {
            if (player.hasCorrectToolForDrops(split.broken)) {
                Block.dropResources(split.broken, level, pos, null, player, player.getMainHandItem());
            }
            player.getMainHandItem().mineBlock(level, split.broken, pos, player);
        }
        player.awardStat(Stats.BLOCK_MINED.get(split.broken.getBlock()));
        player.causeFoodExhaustion(0.005F);
        level.levelEvent(2001, pos, Block.getId(split.broken));
        level.setBlock(pos, split.remaining, 3);
        event.setCanceled(true);
    }

    /** The broken and remaining halves of a double slab, or null if it is not one. */
    @Nullable
    private static Split split(BlockState state, BlockHitResult hit, BlockPos pos) {
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            if (state.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE) {
                return null;
            }
            boolean top = hit.getDirection() == Direction.UP || (hit.getDirection() != Direction.DOWN && hit.getLocation().y - pos.getY() > 0.5);
            return new Split(single(state, top ? SlabType.TOP : SlabType.BOTTOM), single(state, top ? SlabType.BOTTOM : SlabType.TOP));
        }
        return splitVertical(state, hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)));
    }

    /** Vertical slabs (Quark and alike): an enum "type" property with "double" and one value per horizontal direction. */
    @Nullable
    private static Split splitVertical(BlockState state, Vec3 local) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty("type");
        if (!(property instanceof EnumProperty<?> type) || !"double".equals(nameOf(state, type))) {
            return null;
        }
        return splitVertical(state, type, local);
    }

    @Nullable
    private static <T extends Enum<T> & net.minecraft.util.StringRepresentable> Split splitVertical(BlockState state, EnumProperty<T> type, Vec3 local) {
        for (T value : type.getPossibleValues()) {
            Direction direction = Direction.byName(value.getSerializedName());
            if (direction == null || direction.getAxis() == Direction.Axis.Y) {
                continue;
            }
            BlockState half = state.setValue(type, value);
            AABB box = half.getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds().inflate(1.0E-4);
            if (!box.contains(local)) {
                continue;
            }
            T other = type.getValue(direction.getOpposite().getSerializedName()).orElse(null);
            if (other == null) {
                return null;
            }
            return new Split(waterless(half), waterless(state.setValue(type, other)));
        }
        return null;
    }

    private static <T extends Comparable<T>> String nameOf(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static BlockState single(BlockState state, SlabType type) {
        return waterless(state.setValue(BlockStateProperties.SLAB_TYPE, type));
    }

    private static BlockState waterless(BlockState state) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false) : state;
    }
}
