package com.solarbiscuit.terraslabs.client;

import com.solarbiscuit.terraslabs.support.SlabFences;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import com.solarbiscuit.terraslabs.support.SlabSupportState;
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
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A fence whose rails slant to meet a fence half a block higher or lower. Made for one block while it is being drawn
 * (from the renderer mixins) instead of wrapping fence models when they are baked: only fences at a slab step need it,
 * and wrapping would keep hundreds of models per fence loaded in packs that bake models on demand.
 */
public final class FenceSlantModel extends BakedModelWrapper<BakedModel> {
    private static final int STRIDE = 8;
    /** Quads that stay this close to the centre belong to the post. */
    private static final float POST = 5.5F / 16;

    private final float[] slants;

    private FenceSlantModel(BakedModel original, float[] slants) {
        super(original);
        this.slants = slants;
    }

    /** The model to draw at pos: the given one, unless it is a fence next to a slab step. Runs for every block. */
    public static BakedModel wrap(BakedModel model, BlockState state, @Nullable BlockAndTintGetter level, BlockPos pos) {
        if ((((SlabSupportState) state).terraslabs$flags() & SlabSupport.FENCE) == 0 || level == null) {
            return model;
        }
        float[] slants = SlabFences.slants(level, pos, state);
        return slants == null || model instanceof FenceSlantModel ? model : new FenceSlantModel(model, slants);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand, @NotNull ModelData data, @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
        if (quads.isEmpty()) {
            return quads;
        }
        List<BakedQuad> result = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            result.add(slant(quad));
        }
        return result;
    }

    private BakedQuad slant(BakedQuad quad) {
        int[] v = quad.getVertices();
        // The vertex furthest from the centre tells which arm the quad is part of.
        float farX = 0;
        float farZ = 0;
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(v[i * STRIDE]) - 0.5F;
            float z = Float.intBitsToFloat(v[i * STRIDE + 2]) - 0.5F;
            if (x * x + z * z > farX * farX + farZ * farZ) {
                farX = x;
                farZ = z;
            }
        }
        float absX = Math.abs(farX);
        float absZ = Math.abs(farZ);
        if (Math.max(absX, absZ) < POST) {
            return quad;
        }
        int dir;
        if (Math.min(absX, absZ) > 0.5F * Math.max(absX, absZ)) {
            dir = farX > 0 ? (farZ < 0 ? 4 : 5) : (farZ > 0 ? 6 : 7);
        } else {
            dir = absX > absZ ? (farX > 0 ? 1 : 3) : (farZ > 0 ? 2 : 0);
        }
        float rise = slants[dir];
        if (rise == 0) {
            return quad;
        }
        // 0 at the centre, 1 at the edge (or corner) of the block; straight through, so a rail stays one straight line.
        float reach = dir < 4 ? 0.5F : 1;
        v = v.clone();
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(v[i * STRIDE]) - 0.5F;
            float z = Float.intBitsToFloat(v[i * STRIDE + 2]) - 0.5F;
            float along = (x * SlabFences.DX[dir] + z * SlabFences.DZ[dir]) / reach;
            v[i * STRIDE + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(v[i * STRIDE + 1]) + rise * along);
        }
        return new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }
}
