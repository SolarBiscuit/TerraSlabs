package com.solarbiscuit.terraslabs.support;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Which fences connect where a fence line steps onto a slab. Vanilla only joins fences in the same cell, but a fence on
 * a slab that lies beside the ground fence is one cell higher and half a block up, so the line breaks there.
 *
 * <p>Rule, for two neighbouring columns where one stands on a slab in cell s: if the other column has an unlowered fence
 * (or gate) in cell s as well, both stand on the same ground, and every lowered fence joins the fence one cell below its
 * own; otherwise (the slab lies beside a full block) they join in the same cell as usual. Both ends read the same
 * blocks, so they always agree. Connections are kept in the normal north/east/south/west properties (and Diagonal
 * Fences' north_east/..., looked up by name), so there are no extra states; the rails are slanted by FenceSlantModel.
 */
public final class SlabFences {
    /** {@link #partnerCell}: the fence in the neighbouring cell belongs to another one. */
    private static final int UNPAIRED = 2;

    /** Cardinals first, then diagonals; a diagonal's two cardinals are {@link #DIAGONAL_SIDES}. */
    public static final int[] DX = {0, 1, 0, -1, 1, 1, -1, -1};
    public static final int[] DZ = {-1, 0, 1, 0, -1, 1, 1, -1};
    private static final int[] OPPOSITE = {2, 3, 0, 1, 6, 7, 4, 5};
    private static final Direction[] CARDINALS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int[][] DIAGONAL_SIDES = {{0, 1}, {2, 1}, {2, 3}, {0, 3}};
    private static final BooleanProperty[] PROPERTIES = {
            BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST,
            // Properties compare by name and values, so these match Diagonal Blocks' own instances.
            BooleanProperty.create("north_east"), BooleanProperty.create("south_east"),
            BooleanProperty.create("south_west"), BooleanProperty.create("north_west")};

    private SlabFences() {
    }

    private static boolean isFence(BlockState state) {
        return (((SlabSupportState) state).terraslabs$flags() & SlabSupport.FENCE) != 0;
    }

    private static boolean hasDiagonals(BlockState state) {
        return state.hasProperty(PROPERTIES[4]);
    }

    /** A fence or gate that sits lower on slabs. */
    private static boolean joins(BlockState state) {
        return isFence(state) || (state.getBlock() instanceof FenceGateBlock && (SlabSupport.kind(state) & SlabSupport.LOWER) != 0);
    }

    private static boolean isLowered(BlockGetter level, BlockPos pos, BlockState state) {
        return SlabSupport.slabBelow(level, pos, SlabSupport.kind(state)) != SlabSupport.NO_SLAB;
    }

    private static boolean joinsUnlowered(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return joins(state) && !isLowered(level, pos, state);
    }

    /**
     * Where the fence at pos looks for its partner in the neighbouring column: -1, 0 or 1 cells up, or UNPAIRED. 0 means
     * vanilla's own answer stands.
     */
    private static int partnerCell(BlockGetter level, BlockPos pos, int slab, int dx, int dz) {
        BlockPos side = pos.offset(dx, 0, dz);
        BlockState beside = level.getBlockState(side);
        if (slab != SlabSupport.NO_SLAB) {
            boolean besideJoins = joins(beside);
            if ((besideJoins && isLowered(level, side, beside)) || !joinsUnlowered(SlabSupport.fullView(level), side.atY(slab))) {
                return 0;
            }
            return joinsUnlowered(level, side.below()) ? -1 : besideJoins ? UNPAIRED : 0;
        }
        BlockPos up = side.above();
        BlockState above = level.getBlockState(up);
        if (joins(above) && sharesGround(level, pos, up, above)) {
            return 1;
        }
        return joins(beside) && sharesGround(level, pos, side, beside) ? UNPAIRED : 0;
    }

    /** The fence at other stands on a slab, and pos's column has an unlowered fence in that slab's cell. */
    private static boolean sharesGround(BlockGetter level, BlockPos pos, BlockPos other, BlockState otherState) {
        int slab = SlabSupport.slabBelow(level, other, SlabSupport.kind(otherState));
        return slab != SlabSupport.NO_SLAB && (slab == pos.getY() || joinsUnlowered(SlabSupport.fullView(level), pos.atY(slab)));
    }

    private static boolean connects(BlockState fence, BlockState other, boolean sturdy, Direction side) {
        return ((FenceBlock) fence.getBlock()).connectsTo(other, sturdy, side.getOpposite());
    }

    private static boolean hasStraightArm(BlockGetter level, BlockPos pos, BlockState fence, int slab, int dir) {
        return linked(level, pos, fence, dir, partnerCell(level, pos, slab, DX[dir], DZ[dir]));
    }

    private static boolean linked(BlockGetter level, BlockPos pos, BlockState fence, int dir, int cell) {
        Direction side = CARDINALS[dir];
        BlockPos besidePos = pos.relative(side);
        if ((cell == 1 || cell == -1) && connects(fence, level.getBlockState(besidePos.above(cell)), false, side)) {
            return true;
        }
        BlockState beside = level.getBlockState(besidePos);
        if (cell != 0 && joins(beside)) {
            return false;
        }
        return connects(fence, beside, beside.isFaceSturdy(level, besidePos, side.getOpposite()), side);
    }

    /** Called with the state vanilla (or the fence's mod) worked out; corrects the sides that meet a slab step. */
    static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        int slab = SlabSupport.slabBelow(level, pos, SlabSupport.kind(state));
        BlockState result = state;
        for (int dir = 0; dir < 4; dir++) {
            int cell = partnerCell(level, pos, slab, DX[dir], DZ[dir]);
            if (cell != 0) {
                result = result.setValue(PROPERTIES[dir], linked(level, pos, state, dir, cell));
            }
        }
        if (!hasDiagonals(state)) {
            return result;
        }
        for (int dir = 4; dir < 8; dir++) {
            int cell = partnerCell(level, pos, slab, DX[dir], DZ[dir]);
            boolean link = cell == 0 ? state.getValue(PROPERTIES[dir]) : cell != UNPAIRED && attachesDiagonally(level, pos, state, dir, cell);
            if (link) {
                // Like Diagonal Fences: no diagonal where either end already has a straight arm on that side.
                int[] sides = DIAGONAL_SIDES[dir - 4];
                BlockPos otherPos = pos.offset(DX[dir], cell, DZ[dir]);
                BlockState other = level.getBlockState(otherPos);
                link = !result.getValue(PROPERTIES[sides[0]]) && !result.getValue(PROPERTIES[sides[1]]);
                if (link && isFence(other)) {
                    int otherSlab = SlabSupport.slabBelow(level, otherPos, SlabSupport.kind(other));
                    link = !hasStraightArm(level, otherPos, other, otherSlab, OPPOSITE[sides[0]])
                            && !hasStraightArm(level, otherPos, other, otherSlab, OPPOSITE[sides[1]]);
                }
            }
            result = result.setValue(PROPERTIES[dir], link);
        }
        return result;
    }

    private static boolean attachesDiagonally(BlockGetter level, BlockPos pos, BlockState fence, int dir, int cell) {
        BlockState other = level.getBlockState(pos.offset(DX[dir], cell, DZ[dir]));
        if (!isFence(other) || !hasDiagonals(other) || !connects(fence, other, false, Direction.NORTH)) {
            return false;
        }
        // Blocks filling the corner the rails pass through (the slab itself does not reach them).
        BlockPos low = cell < 0 ? pos.below() : pos;
        double x = DX[dir] > 0 ? 1 : 0;
        double z = DZ[dir] > 0 ? 1 : 0;
        return cornerFree(level, low.offset(DX[dir], 0, 0), 1 - x, z) && cornerFree(level, low.offset(0, 0, DZ[dir]), x, 1 - z);
    }

    private static boolean cornerFree(BlockGetter level, BlockPos low, double x, double z) {
        return cellFree(level, low, x, z, 0.5, 1) && cellFree(level, low.above(), x, z, 0, 0.9);
    }

    private static boolean cellFree(BlockGetter level, BlockPos pos, double x, double z, double bottom, double top) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() || !Shapes.joinIsNotEmpty(shape, Shapes.box(x - 0.125, bottom, z - 0.125, x + 0.125, top, z + 0.125), BooleanOp.AND);
    }

    // ---- updates ---------------------------------------------------------------------------------------------------

    /**
     * Partners can be a cell higher or lower (or further up a stack, when a slab or the bottom fence changes), where
     * vanilla sends no shape update. Re-shapes the fences around a changed slab, fence, gate or wall.
     */
    public static void onBlockChanged(Level level, BlockPos pos, BlockState oldState, BlockState newState, int flags, int recursion) {
        byte oldFlags = ((SlabSupportState) oldState).terraslabs$flags();
        byte newFlags = ((SlabSupportState) newState).terraslabs$flags();
        if (((oldFlags | newFlags) & (SlabSupport.BOTTOM_SLAB | SlabSupport.LOWER)) == 0 || (flags & Block.UPDATE_KNOWN_SHAPE) != 0 || recursion <= 0) {
            return;
        }
        boolean slabChanged = ((oldFlags ^ newFlags) & SlabSupport.BOTTOM_SLAB) != 0;
        if (!slabChanged) {
            if (!isBarrier(oldState) && !isBarrier(newState)) {
                return;
            }
            // A changed arm matters only for diagonals: Diagonal Fences re-shapes diagonal neighbours past our hook.
            if (oldState.getBlock() == newState.getBlock() && !(isFence(newState) && hasDiagonals(newState))) {
                return;
            }
        }
        if (!slabChanged && !isLowered(level, pos, oldState) && !isLowered(level, pos, newState) && !loweredNearby(level, pos)) {
            return;
        }
        int shapeFlags = flags & ~(Block.UPDATE_NEIGHBORS | Block.UPDATE_SUPPRESS_DROPS);
        // Upwards until nothing is stacked in any of the columns: the change may lower or raise (or re-pair) a whole stack.
        boolean stacked = true;
        for (int dy = -1; stacked && dy <= 2 * SlabSupport.MAX_STACK; dy++) {
            stacked = dy < 1;
            for (int column = 0; column < 9; column++) {
                BlockPos at = pos.offset(column % 3 - 1, dy, column / 3 - 1);
                if (!level.isLoaded(at)) {
                    continue;
                }
                BlockState state = level.getBlockState(at);
                stacked |= (SlabSupport.kind(state) & SlabSupport.LOWER) != 0;
                if (!isFence(state)) {
                    continue;
                }
                BlockState shaped = Block.updateFromNeighbourShapes(state, level, at);
                if (shaped != state && shaped.is(state.getBlock())) {
                    // Known shape: skips Diagonal Fences' own diagonal update, which only knows same-cell fences.
                    level.setBlock(at, shaped, shapeFlags | Block.UPDATE_KNOWN_SHAPE, recursion - 1);
                    shaped.updateNeighbourShapes(level, at, shapeFlags, recursion - 1);
                    onBlockChanged(level, at, state, shaped, shapeFlags, recursion - 1);
                }
            }
        }
    }

    private static boolean isBarrier(BlockState state) {
        Block block = state.getBlock();
        return block instanceof FenceBlock || block instanceof WallBlock || block instanceof FenceGateBlock;
    }

    private static boolean loweredNearby(Level level, BlockPos pos) {
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (level.isLoaded(at)) {
                BlockState state = level.getBlockState(at);
                if (isLowered(level, at, state)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- drawing ---------------------------------------------------------------------------------------------------

    /**
     * How far each arm (in DX/DZ order) rises towards its end, or null if none does. Two fences meet halfway; a gate
     * cannot slant, so a fence beside one covers the whole difference. Follows what the states say, so fences saved
     * before their partners were updated are drawn joined to the fence they were saved with.
     */
    @Nullable
    public static float[] slants(BlockGetter level, BlockPos pos, BlockState state) {
        float[] slants = null;
        int slab = SlabSupport.slabBelow(level, pos, SlabSupport.kind(state));
        int count = hasDiagonals(state) ? 8 : 4;
        for (int dir = 0; dir < count; dir++) {
            if (!state.getValue(PROPERTIES[dir])) {
                continue;
            }
            float rise = 0;
            BlockState partner = null;
            int cell = partnerCell(level, pos, slab, DX[dir], DZ[dir]);
            if (cell == 1 || cell == -1) {
                BlockState other = level.getBlockState(pos.offset(DX[dir], cell, DZ[dir]));
                if (isFence(other) ? other.hasProperty(PROPERTIES[OPPOSITE[dir]]) && other.getValue(PROPERTIES[OPPOSITE[dir]])
                        : dir < 4 && connects(state, other, false, CARDINALS[dir])) {
                    partner = other;
                    rise = cell * 0.5F;
                }
            }
            if (partner == null) {
                BlockPos side = pos.offset(DX[dir], 0, DZ[dir]);
                partner = level.getBlockState(side);
                if (joins(partner)) {
                    rise = (slab != SlabSupport.NO_SLAB ? 0.5F : 0) - (isLowered(level, side, partner) ? 0.5F : 0);
                }
            }
            if (rise != 0) {
                if (slants == null) {
                    slants = new float[8];
                }
                slants[dir] = isFence(partner) ? rise / 2 : rise;
            }
        }
        return slants;
    }
}
