package com.solarbiscuit.terraslabs.client;

import com.solarbiscuit.terraslabs.mixed.MixedSlabBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws a mixed slab as its two halves' own models. The top half's tint indices are shifted by TOP_TINT. Shifted quads
 * are cached per source quad (this model is rebuilt on every resource reload, which drops the cache), so re-meshing a
 * chunk does not allocate them again. Random model variants still come from the per-position random, as before.
 */
public final class MixedSlabModel extends BakedModelWrapper<BakedModel> {
    public static final int TOP_TINT = 1000;
    /** Models that build new quads on every call would grow the cache without bound: stop caching past this size. */
    private static final int MAX_CACHED_QUADS = 8192;

    /** Source quad -> the same quad with TOP_TINT added to its tint index. BakedQuad has identity equality. */
    private final Map<BakedQuad, BakedQuad> topTinted = new ConcurrentHashMap<>();

    public MixedSlabModel(BakedModel placeholder) {
        super(placeholder);
    }

    private static BakedModel modelOf(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand, @NotNull ModelData data, @Nullable RenderType renderType) {
        BlockState bottom = data.get(MixedSlabBlockEntity.BOTTOM);
        BlockState top = data.get(MixedSlabBlockEntity.TOP);
        if (bottom == null || top == null) {
            return List.of();
        }
        List<BakedQuad> out = addHalf(null, bottom, top, false, side, rand, renderType);
        out = addHalf(out, top, bottom, true, side, rand, renderType);
        return out == null ? List.of() : out;
    }

    /** Adds one half's quads, creating the list on the first quad; returns the (possibly still null) list. */
    @Nullable
    private List<BakedQuad> addHalf(@Nullable List<BakedQuad> out, BlockState half, BlockState other, boolean upper, @Nullable Direction side,
                                    RandomSource rand, @Nullable RenderType renderType) {
        if (half.isAir()) {
            return out;
        }
        BakedModel model = modelOf(half);
        if (renderType != null && !model.getRenderTypes(half, rand, ModelData.EMPTY).contains(renderType)) {
            return out;
        }
        boolean hideInner = side == null && other.canOcclude();
        List<BakedQuad> quads = model.getQuads(half, side, rand, ModelData.EMPTY, renderType);
        for (BakedQuad quad : quads) {
            if (hideInner && quad.getDirection() == (upper ? Direction.DOWN : Direction.UP)) {
                continue; // the face between the two halves is never visible
            }
            if (out == null) {
                out = new ArrayList<>(quads.size() * 2);
            }
            out.add(upper && quad.getTintIndex() >= 0 ? topTinted(quad) : quad);
        }
        return out;
    }

    private BakedQuad topTinted(BakedQuad quad) {
        BakedQuad cached = topTinted.get(quad);
        if (cached != null) {
            return cached;
        }
        BakedQuad shifted = new BakedQuad(quad.getVertices(), quad.getTintIndex() + TOP_TINT, quad.getDirection(), quad.getSprite(),
                quad.isShade(), quad.hasAmbientOcclusion());
        if (topTinted.size() < MAX_CACHED_QUADS) {
            BakedQuad raced = topTinted.putIfAbsent(quad, shifted);
            return raced != null ? raced : shifted;
        }
        return shifted;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data) {
        BlockState bottom = data.get(MixedSlabBlockEntity.BOTTOM);
        BlockState top = data.get(MixedSlabBlockEntity.TOP);
        if (bottom == null || top == null) {
            return super.getRenderTypes(state, rand, data);
        }
        ChunkRenderTypeSet bottomTypes = modelOf(bottom).getRenderTypes(bottom, rand, ModelData.EMPTY);
        ChunkRenderTypeSet topTypes = modelOf(top).getRenderTypes(top, rand, ModelData.EMPTY);
        return bottomTypes == topTypes ? bottomTypes : ChunkRenderTypeSet.union(bottomTypes, topTypes);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(@NotNull ModelData data) {
        BlockState bottom = data.get(MixedSlabBlockEntity.BOTTOM);
        return bottom == null || bottom.isAir() ? super.getParticleIcon(data) : modelOf(bottom).getParticleIcon(ModelData.EMPTY);
    }
}
