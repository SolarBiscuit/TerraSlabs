package com.solarbiscuit.terraslabs.support;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.jetbrains.annotations.Nullable;

/**
 * How far a rail is drawn below its block, as a function of position in the block. Rails on a bottom slab sit half
 * a block lower; the rails joining them slope over half a block (22.5 degrees) instead of a full block:
 * <ul>
 *   <li>an ascending rail whose top end meets a slab rail rises only half a block,</li>
 *   <li>a slab rail (straight, curved or the foot of a slope) rises back up to an ordinary rail it joins at the same
 *       height.</li>
 * </ul>
 * Both rails at a joint work out its height with the same rule ({@link #edge}), so their ends always meet.
 * Physics are untouched: minecarts move exactly as on vanilla track and are only drawn (and seat riders) lower.
 * Works for any BaseRailBlock, so modded rails (UtilitiX...) behave the same.
 */
public final class RailRamp {
    /** Draw offset in blocks at a point (x, z), each 0..1 across the block. */
    public sealed interface Ramp {
        float at(float x, float z);
    }

    /** dy = start + slope * u, where u is x (alongX) or z. */
    public record Linear(float start, float slope, boolean alongX) implements Ramp {
        @Override
        public float at(float x, float z) {
            return start + slope * (alongX ? x : z);
        }
    }

    /**
     * A curve going round the block corner (cx, cz): dy turns from {@code onZSide} where the track leaves through the
     * north/south side to {@code onXSide} where it leaves through the east/west side, by angle round the corner, so
     * each end is level across the track like the rail it joins.
     */
    public record Arc(float cx, float cz, float onZSide, float onXSide) implements Ramp {
        @Override
        public float at(float x, float z) {
            float t = (float) (Mth.atan2(Math.abs(z - cz), Math.abs(x - cx)) / (Math.PI / 2));
            return onZSide + (onXSide - onZSide) * t;
        }
    }

    private static final Ramp FLAT_LOWERED = new Linear(-0.5F, 0.0F, true);

    private RailRamp() {
    }

    @Nullable
    public static Ramp compute(BlockGetter level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof BaseRailBlock rail) || (SlabSupport.kind(state) & SlabSupport.RAIL) == 0) {
            return null;
        }
        RailShape shape = rail.getRailDirection(state, level, pos, null);
        boolean lowered = SlabSupport.isBottomSlab(level.getBlockState(pos.below()));
        Direction up = uphill(shape);
        if (!lowered) {
            if (up != null) {
                return isLoweredRail(level, pos.relative(up).above()) ? between(up, 0.0F, -0.5F) : null;
            }
            // Rails that cannot slope (UtilitiX highspeed and reinforced rails) stay flat next to a slab rail one block
            // up; draw them rising half a block towards it instead.
            return switch (shape) {
                case NORTH_SOUTH -> risingFlat(level, pos, Direction.NORTH, Direction.SOUTH);
                case EAST_WEST -> risingFlat(level, pos, Direction.WEST, Direction.EAST);
                default -> null;
            };
        }
        if (up != null) {
            BlockPos next = pos.relative(up).above();
            boolean ordinaryAbove = BaseRailBlock.isRail(level.getBlockState(next)) && !isLoweredRail(level, next);
            return between(up, edge(level, pos, up.getOpposite()), ordinaryAbove ? 0.0F : -0.5F);
        }
        return switch (shape) {
            case NORTH_SOUTH -> straight(level, pos, Direction.NORTH, Direction.SOUTH);
            case EAST_WEST -> straight(level, pos, Direction.WEST, Direction.EAST);
            case SOUTH_EAST -> curve(level, pos, Direction.SOUTH, Direction.EAST);
            case SOUTH_WEST -> curve(level, pos, Direction.SOUTH, Direction.WEST);
            case NORTH_WEST -> curve(level, pos, Direction.NORTH, Direction.WEST);
            case NORTH_EAST -> curve(level, pos, Direction.NORTH, Direction.EAST);
            default -> FLAT_LOWERED;
        };
    }

    /** Vertical draw offset of a minecart at this point on the track, or 0. */
    public static double visualDy(BlockGetter level, double x, double y, double z) {
        int i = Mth.floor(x);
        int j = Mth.floor(y);
        int k = Mth.floor(z);
        if (level.getBlockState(new BlockPos(i, j - 1, k)).is(BlockTags.RAILS)) {
            j--;
        }
        BlockPos pos = new BlockPos(i, j, k);
        Ramp ramp = compute(level, pos, level.getBlockState(pos));
        if (ramp == null) {
            return 0;
        }
        return ramp.at((float) (x - i), (float) (z - k));
    }

    private static boolean isLoweredRail(BlockGetter level, BlockPos pos) {
        return BaseRailBlock.isRail(level.getBlockState(pos)) && SlabSupport.isBottomSlab(level.getBlockState(pos.below()));
    }

    /** A slab rail ends level with an ordinary rail beside it, otherwise half a block down. */
    private static Ramp straight(BlockGetter level, BlockPos pos, Direction negative, Direction positive) {
        float from = edge(level, pos, negative);
        float to = edge(level, pos, positive);
        return new Linear(from, to - from, negative.getAxis() == Direction.Axis.X);
    }

    private static Ramp curve(BlockGetter level, BlockPos pos, Direction zSide, Direction xSide) {
        float onZSide = edge(level, pos, zSide);
        float onXSide = edge(level, pos, xSide);
        if (onZSide == onXSide) {
            return onZSide == 0 ? new Linear(0.0F, 0.0F, true) : FLAT_LOWERED;
        }
        return new Arc(xSide == Direction.EAST ? 1.0F : 0.0F, zSide == Direction.SOUTH ? 1.0F : 0.0F, onZSide, onXSide);
    }

    @Nullable
    private static Ramp risingFlat(BlockGetter level, BlockPos pos, Direction negative, Direction positive) {
        float from = isLoweredRail(level, pos.relative(negative).above()) ? 0.5F : 0.0F;
        float to = isLoweredRail(level, pos.relative(positive).above()) ? 0.5F : 0.0F;
        return from == 0 && to == 0 ? null : new Linear(from, to - from, negative.getAxis() == Direction.Axis.X);
    }

    /** A rail sitting on a slab one block up the track from a rail that cannot slope: the cart steps up onto it. */
    public static BlockPos stepUp(BlockGetter level, BlockPos pos) {
        if (!SlabSupport.railsOnSlabs() || BaseRailBlock.isRail(level.getBlockState(pos))) {
            return pos;
        }
        BlockPos above = pos.above();
        return SlabSupport.isBottomSlab(level.getBlockState(pos)) && BaseRailBlock.isRail(level.getBlockState(above)) ? above : pos;
    }

    /**
     * Height of a slab rail's end on the given side: level (0) when an ordinary rail beside it runs into that side at
     * the same height, otherwise half a block down. Ordinary rails there (flat, curved or the foot of a slope) are
     * drawn unlowered, so this is where both ends meet. A rail beside it that does not lead into this side (a
     * crossing track, a slope's top end) does not count.
     */
    private static float edge(BlockGetter level, BlockPos pos, Direction direction) {
        BlockPos next = pos.relative(direction);
        BlockState state = level.getBlockState(next);
        if (!(state.getBlock() instanceof BaseRailBlock rail) || isLoweredRail(level, next)) {
            return -0.5F;
        }
        return leavesAtLevel(rail.getRailDirection(state, level, next, null), direction.getOpposite()) ? 0.0F : -0.5F;
    }

    /** Whether a rail of this shape leaves its block through {@code side} at its own height (a slope only at its foot). */
    private static boolean leavesAtLevel(RailShape shape, Direction side) {
        return switch (shape) {
            case NORTH_SOUTH -> side == Direction.NORTH || side == Direction.SOUTH;
            case EAST_WEST -> side == Direction.EAST || side == Direction.WEST;
            case ASCENDING_EAST -> side == Direction.WEST;
            case ASCENDING_WEST -> side == Direction.EAST;
            case ASCENDING_NORTH -> side == Direction.SOUTH;
            case ASCENDING_SOUTH -> side == Direction.NORTH;
            case SOUTH_EAST -> side == Direction.SOUTH || side == Direction.EAST;
            case SOUTH_WEST -> side == Direction.SOUTH || side == Direction.WEST;
            case NORTH_WEST -> side == Direction.NORTH || side == Direction.WEST;
            case NORTH_EAST -> side == Direction.NORTH || side == Direction.EAST;
        };
    }

    /** Offsets at the low and high end of a rail that climbs towards {@code up}. */
    private static Ramp between(Direction up, float low, float high) {
        boolean alongX = up.getAxis() == Direction.Axis.X;
        return up.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? new Linear(low, high - low, alongX)
                : new Linear(high, low - high, alongX);
    }

    @Nullable
    private static Direction uphill(RailShape shape) {
        return switch (shape) {
            case ASCENDING_EAST -> Direction.EAST;
            case ASCENDING_WEST -> Direction.WEST;
            case ASCENDING_NORTH -> Direction.NORTH;
            case ASCENDING_SOUTH -> Direction.SOUTH;
            default -> null;
        };
    }
}
