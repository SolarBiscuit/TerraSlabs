package com.solarbiscuit.terraslabs.slab;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * One natural block that gets a TerraSlabs slab.
 *
 * @param kind    how the slab behaves (see {@link Kind})
 * @param partner COVER: the block it decays to and spreads onto (dirt for grass). FARMLAND: the block it turns back into.
 * @param spreads whether a cover spreads onto its partner like grass does
 * @param tool    mining tool; null picks one from the source block's sound type
 * @param tillsTo the block a hoe turns the source into (farmland for dirt and grass), or null
 */
public record SlabSource(ResourceLocation source, Kind kind, @Nullable ResourceLocation partner, boolean spreads, @Nullable Tool tool,
                         @Nullable ResourceLocation tillsTo) {
    public enum Tool { PICKAXE, SHOVEL, AXE, HOE }

    public enum Kind {
        PLAIN,
        /** Grass-like: the side texture keeps its top fringe; turns into the partner's slab when covered. */
        COVER,
        /** Farmland: bottom slab only, hydrates and holds crops; turns into the partner's slab when trampled or dry. */
        FARMLAND
    }

    public boolean cover() {
        return kind == Kind.COVER;
    }

    public SlabSource withTillsTo(String block) {
        return new SlabSource(source, kind, partner, spreads, tool, new ResourceLocation(block));
    }

    public static SlabSource plain(String source) {
        return new SlabSource(new ResourceLocation(source), Kind.PLAIN, null, false, null, null);
    }

    public static SlabSource plain(String source, Tool tool) {
        return new SlabSource(new ResourceLocation(source), Kind.PLAIN, null, false, tool, null);
    }

    public static SlabSource spreading(String source, String partner) {
        return new SlabSource(new ResourceLocation(source), Kind.COVER, new ResourceLocation(partner), true, null, null);
    }

    public static SlabSource decaying(String source, String partner) {
        return new SlabSource(new ResourceLocation(source), Kind.COVER, new ResourceLocation(partner), false, null, null);
    }

    public static SlabSource farmland(String source, String revertsTo) {
        return new SlabSource(new ResourceLocation(source), Kind.FARMLAND, new ResourceLocation(revertsTo), false, Tool.SHOVEL, null);
    }
}
