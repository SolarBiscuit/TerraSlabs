package com.solarbiscuit.terraslabs.slab;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Uses the block's generated "<source> Slab" name. */
public class TerrainSlabItem extends BlockItem {
    public TerrainSlabItem(TerrainSlabBlock block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return getBlock().getName();
    }
}
