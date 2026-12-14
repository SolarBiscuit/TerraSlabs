package com.solarbiscuit.terraslabs.client;

import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Redstone dust climbs the side of the block between it and higher connected dust. Vanilla only knows full-block
 * steps; with dust on slabs the steps can be half a block (slab beside a full block, ground beside a slab) or one and a
 * half. This wrapper draws the climbing piece at the real height, adding one where vanilla draws a flat connection.
 * Dust with no slab involved gets no model data and is drawn untouched.
 */
public final class RedstoneStepModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<float[]> HEIGHTS = new ModelProperty<>();
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int STRIDE = 8;
    private static final float EDGE = 0.03F;

    public RedstoneStepModel(BakedModel original) {
        super(original);
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData data) {
        ModelData base = super.getModelData(level, pos, state, data);
        float[] heights = climbHeights(level, pos, state);
        return heights == null ? base : base.derive().with(HEIGHTS, heights).build();
    }

    /** Height of the climbing piece per side (NESW), or null when every side matches vanilla. */
    @Nullable
    private static float[] climbHeights(BlockGetter level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof RedStoneWireBlock wire)) {
            return null;
        }
        float self = surface(level, pos);
        float[] heights = null;
        for (int i = 0; i < 4; i++) {
            Direction side = SIDES[i];
            RedstoneSide connection = state.getValue(property(side));
            if (connection == RedstoneSide.NONE) {
                continue;
            }
            float vanilla = connection == RedstoneSide.UP ? 1 : 0;
            float wanted = vanilla;
            BlockPos beside = pos.relative(side);
            BlockState onTop = level.getBlockState(beside.above());
            if (onTop.is(wire)) {
                wanted = 1 + surface(level, beside.above()) - self;
            } else if (SlabSupport.isBottomSlab(level.getBlockState(beside)) && onTop.canRedstoneConnectTo(level, beside.above(), side)) {
                // A component standing on the slab: climb to where it sits (half a block if it sits on the slab).
                wanted = 1 + componentBase(level, beside.above(), onTop) - self;
            } else if (level.getBlockState(beside).is(wire)) {
                wanted = Math.max(0, surface(level, beside) - self);
            }
            if (wanted != vanilla) {
                if (heights == null) {
                    heights = new float[]{-1, -1, -1, -1};
                }
                heights[i] = wanted;
            }
        }
        return heights;
    }

    /** Where the dust lies, relative to its block: half a block down on a slab. */
    private static float surface(BlockGetter level, BlockPos pos) {
        return SlabSupport.isBottomSlab(level.getBlockState(pos.below())) ? -0.5F : 0.0F;
    }

    /** Bottom of a component relative to its block: lowered components sit on the slab, others above it. */
    private static float componentBase(BlockGetter level, BlockPos pos, BlockState state) {
        return SlabSupport.yOffset(state, level, pos) < 0 ? -0.5F : 0.0F;
    }

    private static EnumProperty<RedstoneSide> property(Direction side) {
        return RedStoneWireBlock.PROPERTY_BY_DIRECTION.get(side);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand, @NotNull ModelData data, @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
        float[] heights = data.get(HEIGHTS);
        if (heights == null || state == null) {
            return quads;
        }
        List<BakedQuad> out = new ArrayList<>(quads);
        for (int i = 0; i < 4; i++) {
            if (heights[i] < 0) {
                continue;
            }
            Direction direction = SIDES[i];
            out.removeIf(quad -> isClimb(quad, direction));
            if (heights[i] == 0) {
                continue;
            }
            // The climbing piece as vanilla would draw it, taken from the state that has an UP connection on this side.
            BlockState climbing = state.setValue(property(direction), RedstoneSide.UP);
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(climbing);
            for (BakedQuad quad : model.getQuads(climbing, side, rand, ModelData.EMPTY, renderType)) {
                if (isClimb(quad, direction)) {
                    out.add(scaled(quad, heights[i]));
                }
            }
        }
        return out;
    }

    /** A vertical quad standing on this side's edge of the block. */
    private static boolean isClimb(BakedQuad quad, Direction direction) {
        int[] v = quad.getVertices();
        float maxY = 0;
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(v[i * STRIDE]);
            float z = Float.intBitsToFloat(v[i * STRIDE + 2]);
            boolean onEdge = switch (direction) {
                case NORTH -> z <= EDGE;
                case SOUTH -> z >= 1 - EDGE;
                case WEST -> x <= EDGE;
                default -> x >= 1 - EDGE;
            };
            if (!onEdge) {
                return false;
            }
            maxY = Math.max(maxY, Float.intBitsToFloat(v[i * STRIDE + 1]));
        }
        return maxY > 0.25F;
    }

    private static BakedQuad scaled(BakedQuad quad, float height) {
        int[] v = Arrays.copyOf(quad.getVertices(), quad.getVertices().length);
        for (int i = 0; i < 4; i++) {
            v[i * STRIDE + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(v[i * STRIDE + 1]) * height);
        }
        return new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }
}
