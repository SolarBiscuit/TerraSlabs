package com.solarbiscuit.terraslabs.client;

import com.solarbiscuit.terraslabs.support.RailRamp;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Wraps every rail model. Rails that are not on or next to a slab get no model data and are drawn untouched; the rest
 * have their vertices moved down by the ramp at each vertex, which lowers, slopes or (for curves) bends the track.
 */
public final class RailRampModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<RailRamp.Ramp> RAMP = new ModelProperty<>();
    private static final int STRIDE = 8;

    public RailRampModel(BakedModel original) {
        super(original);
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData data) {
        ModelData base = super.getModelData(level, pos, state, data);
        RailRamp.Ramp ramp = RailRamp.compute(level, pos, state);
        return ramp == null ? base : base.derive().with(RAMP, ramp).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand, @NotNull ModelData data, @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
        RailRamp.Ramp ramp = data.get(RAMP);
        if (ramp == null || quads.isEmpty()) {
            return quads;
        }
        List<BakedQuad> moved = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            int[] v = quad.getVertices().clone();
            for (int i = 0; i < 4; i++) {
                float x = Float.intBitsToFloat(v[i * STRIDE]);
                float y = Float.intBitsToFloat(v[i * STRIDE + 1]);
                float z = Float.intBitsToFloat(v[i * STRIDE + 2]);
                v[i * STRIDE + 1] = Float.floatToRawIntBits(y + ramp.at(x, z));
            }
            moved.add(new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return moved;
    }
}
