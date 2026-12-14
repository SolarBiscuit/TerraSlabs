package com.solarbiscuit.terraslabs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A slab model cut from the source block's baked model once, at bake time: side faces are clipped to the slab's half
 * (with matching UVs) and the cap moves to y=0.5. Tints, AO and render types are kept, so overlays (grass sides),
 * modded textures and resource-pack retextures all carry over. The quads are static: no per-frame work.
 *
 * <p>Quads are stored in compact immutable lists, one set per render type in small parallel arrays (models have one
 * or two render types, so a linear identity scan beats hashing), and the combined lists are shared when there is a
 * single render type.
 */
public final class DerivedSlabModel extends BakedModelWrapper<BakedModel> {
    private static final int STRIDE = 8; // ints per vertex in DefaultVertexFormat.BLOCK
    private static final float EPS = 1.0E-4F;
    private static final Direction[] SIDES_AND_NULL = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};

    private final ChunkRenderTypeSet renderTypes;
    /** The render types, and for each its quads indexed by cull face ordinal, with index 6 for unculled quads. */
    private final RenderType[] types;
    private final List<BakedQuad>[][] typeQuads;
    private final List<BakedQuad>[] allQuads;
    /** Item rendering asks for this on every frame; build it once. */
    private final List<BakedModel> renderPasses = List.of(this);

    @SuppressWarnings("unchecked")
    public DerivedSlabModel(BakedModel source, BlockState sourceState, SlabType type, boolean keepTopOfSides) {
        super(source);
        RandomSource random = RandomSource.create(42L);
        renderTypes = source.getRenderTypes(sourceState, random, ModelData.EMPTY);
        // Top of the source model: 1 for full blocks, 15/16 for farmland and similar.
        float height = 0;
        for (RenderType renderType : renderTypes) {
            for (Direction cull : SIDES_AND_NULL) {
                random.setSeed(42L);
                for (BakedQuad quad : source.getQuads(sourceState, cull, random, ModelData.EMPTY, renderType)) {
                    for (float y : ys(quad)) {
                        height = Math.max(height, y);
                    }
                }
            }
        }
        if (height <= 0.5F + EPS) {
            height = 1.0F;
        }
        List<RenderType> typeList = new ArrayList<>();
        List<List<BakedQuad>[]> quadList = new ArrayList<>();
        List<BakedQuad>[] all = newLists();
        for (RenderType renderType : renderTypes) {
            List<BakedQuad>[] lists = newLists();
            for (Direction cull : SIDES_AND_NULL) {
                random.setSeed(42L);
                for (BakedQuad quad : source.getQuads(sourceState, cull, random, ModelData.EMPTY, renderType)) {
                    add(lists, cull, quad, type, keepTopOfSides, height);
                }
            }
            for (int i = 0; i < 7; i++) {
                all[i].addAll(lists[i]);
            }
            typeList.add(renderType);
            quadList.add(freeze(lists));
        }
        types = typeList.toArray(new RenderType[0]);
        typeQuads = quadList.toArray(new List[0][]);
        allQuads = typeQuads.length == 1 ? typeQuads[0] : freeze(all);
    }

    @SuppressWarnings("unchecked")
    private static List<BakedQuad>[] freeze(List<BakedQuad>[] lists) {
        List<BakedQuad>[] frozen = new List[lists.length];
        for (int i = 0; i < lists.length; i++) {
            frozen[i] = List.copyOf(lists[i]);
        }
        return frozen;
    }

    @SuppressWarnings("unchecked")
    private static List<BakedQuad>[] newLists() {
        List<BakedQuad>[] lists = new List[7];
        for (int i = 0; i < 7; i++) {
            lists[i] = new ArrayList<>();
        }
        return lists;
    }

    /** @param height the top of the source model; a bottom slab of it is 0.5 lower (farmland: 15/16 becomes 7/16) */
    private static void add(List<BakedQuad>[] lists, @Nullable Direction cull, BakedQuad quad, SlabType type, boolean keepTopOfSides, float height) {
        if (type == SlabType.DOUBLE) {
            lists[index(cull)].add(quad);
            return;
        }
        boolean bottom = type == SlabType.BOTTOM;
        float[] y = ys(quad);
        float min = Math.min(Math.min(y[0], y[1]), Math.min(y[2], y[3]));
        float max = Math.max(Math.max(y[0], y[1]), Math.max(y[2], y[3]));
        // The face the slab rests on stays where it is.
        if (bottom ? max <= EPS : min >= 1 - EPS) {
            lists[index(cull)].add(quad);
            return;
        }
        // The opposite cap moves to the middle and is no longer on the block boundary.
        if (bottom ? min >= height - EPS : max <= EPS) {
            lists[6].add(shift(quad, bottom ? -0.5F : 0.5F));
            return;
        }
        // Everything else is clipped to the slab's half. A grass-like bottom slab shows the top half of its sides
        // (with the green fringe) moved down, instead of the bottom half.
        BakedQuad clipped;
        if (bottom && keepTopOfSides) {
            clipped = clip(quad, 0.5F, height);
            clipped = clipped == null ? null : shift(clipped, -0.5F);
        } else {
            clipped = bottom ? clip(quad, 0.0F, height - 0.5F) : clip(quad, 0.5F, 1.0F);
        }
        if (clipped != null) {
            boolean onBoundary = cull != null && cull.getAxis() != Direction.Axis.Y;
            lists[onBoundary ? index(cull) : 6].add(clipped);
        }
    }

    private static int index(@Nullable Direction cull) {
        return cull == null ? 6 : cull.ordinal();
    }

    private static float[] ys(BakedQuad quad) {
        int[] v = quad.getVertices();
        float[] y = new float[4];
        for (int i = 0; i < 4; i++) {
            y[i] = Float.intBitsToFloat(v[i * STRIDE + 1]);
        }
        return y;
    }

    private static BakedQuad shift(BakedQuad quad, float dy) {
        int[] v = quad.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            v[i * STRIDE + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(v[i * STRIDE + 1]) + dy);
        }
        return new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    /**
     * Clamps the quad's vertices to [lo, hi] in y, moving each clamped vertex's UV along its vertical edge so the
     * texture is cut rather than squashed. Returns null if nothing of the quad is left.
     */
    @Nullable
    private static BakedQuad clip(BakedQuad quad, float lo, float hi) {
        int[] src = quad.getVertices();
        float[] y = ys(quad);
        float min = Math.min(Math.min(y[0], y[1]), Math.min(y[2], y[3]));
        float max = Math.max(Math.max(y[0], y[1]), Math.max(y[2], y[3]));
        if (max <= lo + EPS || min >= hi - EPS) {
            return null;
        }
        int[] v = src.clone();
        for (int i = 0; i < 4; i++) {
            float yi = y[i];
            float target = yi > hi ? hi : yi < lo ? lo : yi;
            if (target == yi) {
                continue;
            }
            int j = partner(src, i);
            if (j >= 0 && Math.abs(y[j] - yi) > EPS) {
                float t = (target - y[j]) / (yi - y[j]);
                for (int k = 4; k <= 5; k++) {
                    float uj = Float.intBitsToFloat(src[j * STRIDE + k]);
                    float ui = Float.intBitsToFloat(src[i * STRIDE + k]);
                    v[i * STRIDE + k] = Float.floatToRawIntBits(uj + t * (ui - uj));
                }
            }
            v[i * STRIDE + 1] = Float.floatToRawIntBits(target);
        }
        return new BakedQuad(v, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    /** The other vertex on the same vertical edge (same x and z), or -1. */
    private static int partner(int[] v, int i) {
        float x = Float.intBitsToFloat(v[i * STRIDE]);
        float z = Float.intBitsToFloat(v[i * STRIDE + 2]);
        for (int j = 0; j < 4; j++) {
            if (j != i && Math.abs(Float.intBitsToFloat(v[j * STRIDE]) - x) < EPS && Math.abs(Float.intBitsToFloat(v[j * STRIDE + 2]) - z) < EPS) {
                return j;
            }
        }
        return -1;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        return allQuads[index(side)];
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand, @NotNull ModelData data, @Nullable RenderType renderType) {
        int face = index(side);
        if (renderType != null) {
            for (int i = 0; i < types.length; i++) {
                if (types[i] == renderType) {
                    return typeQuads[i][face];
                }
            }
        }
        return allQuads[face];
    }

    // BakedModelWrapper hands these to the source model, which would draw the full block in hands and inventories.

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
        getTransforms().getTransform(context).apply(leftHand, poseStack);
        return this;
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return renderPasses;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data) {
        return renderTypes;
    }
}
