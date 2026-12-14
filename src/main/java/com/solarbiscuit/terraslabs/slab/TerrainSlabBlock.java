package com.solarbiscuit.terraslabs.slab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A slab of a natural block. Its look, sounds, hardness and name all come from the source block. */
public class TerrainSlabBlock extends SlabBlock {
    protected final SlabSource source;
    protected final Block sourceBlock;
    /** Cover slabs that spread onto this slab (set when this slab's source is some cover's partner). */
    private CoverSlabBlock[] spreadFrom = new CoverSlabBlock[0];
    /** Extra slab-only drop for this source, resolved once blocks are registered; its item is looked up on first use. */
    @Nullable
    private BonusDrop bonus;
    @Nullable
    private volatile Item bonusItem;

    public TerrainSlabBlock(SlabSource source, Block sourceBlock, Properties properties) {
        super(properties);
        this.source = source;
        this.sourceBlock = sourceBlock;
    }

    public SlabSource source() {
        return source;
    }

    public Block sourceBlock() {
        return sourceBlock;
    }

    /** The full block this slab stands in for: used for plant support checks and for the model. */
    public BlockState sourceState(BlockState slabState) {
        return sourceBlock.defaultBlockState();
    }

    /** Called once every TerraSlabs slab is registered: resolves links that need other blocks to exist. */
    final void resolveLinks() {
        bonus = BONUS_DROPS.get(ForgeRegistries.BLOCKS.getKey(sourceBlock).toString());
        resolvePartner();
    }

    void resolvePartner() {
    }

    void addSpreadFrom(CoverSlabBlock cover) {
        CoverSlabBlock[] grown = java.util.Arrays.copyOf(spreadFrom, spreadFrom.length + 1);
        grown[spreadFrom.length] = cover;
        spreadFrom = grown;
    }

    @Override
    public MutableComponent getName() {
        return Component.translatableWithFallback(getDescriptionId(), "%s Slab", sourceBlock.getName());
    }

    /**
     * Drops what the source block would (its own loot table, so Silk Touch, Fortune, flint from gravel, snowballs from
     * snow and other mods' loot modifiers all apply), with any block that has a TerraSlabs slab turned into that slab
     * (grass drops a dirt slab) and other items halved for a single slab when there are two or more of them.
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        boolean full = state.getValue(TYPE) == SlabType.DOUBLE;
        List<ItemStack> sourceDrops = sourceState(state).getDrops(params);
        List<ItemStack> drops = new ArrayList<>(sourceDrops.size() + 1);
        for (ItemStack stack : sourceDrops) {
            TerrainSlabBlock slab = stack.getItem() instanceof BlockItem blockItem ? SlabSources.slabFor(blockItem.getBlock()) : null;
            if (slab != null) {
                drops.add(new ItemStack(slab, stack.getCount() * (full ? 2 : 1)));
            } else if (!full && stack.getCount() >= 2) {
                drops.add(stack.copyWithCount((stack.getCount() + 1) / 2));
            } else {
                drops.add(stack);
            }
        }
        BonusDrop bonus = this.bonus;
        if (bonus != null && !silkTouch(params)) {
            Item item = bonusItem(bonus);
            ServerLevel level = params.getLevel();
            if (item != Items.AIR && level.random.nextFloat() < bonus.chance * (full ? 2 : 1)) {
                drops.add(new ItemStack(item));
            }
        }
        return drops;
    }

    private record BonusDrop(String item, float chance) {
    }

    /** The bonus item, or AIR when its mod is absent. Looked up once (items register after blocks). */
    private Item bonusItem(BonusDrop bonus) {
        Item item = bonusItem;
        if (item == null) {
            item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(bonus.item));
            if (item == null) {
                item = Items.AIR;
            }
            bonusItem = item;
        }
        return item;
    }

    /** Extra drops that only make sense for the slab (the item's mod need not be installed). */
    private static final Map<String, BonusDrop> BONUS_DROPS = Map.of(
            "minecraft:gravel", new BonusDrop("twigs:pebble", 0.1F)
    );

    protected static boolean silkTouch(LootParams.Builder params) {
        ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
        return tool != null && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, tool) > 0;
    }

    /** Hoeing a bottom slab gives the tilled block's slab (farmland slab, dirt slab); a double slab gives the full block. */
    @Nullable
    @Override
    public BlockState getToolModifiedState(BlockState state, UseOnContext context, ToolAction action, boolean simulate) {
        if (action == ToolActions.HOE_TILL && source.tillsTo() != null && context.getClickedFace() != Direction.DOWN
                && state.getValue(TYPE) != SlabType.TOP && !state.getValue(WATERLOGGED)
                && context.getLevel().getBlockState(context.getClickedPos().above()).isAir()) {
            Block tilled = ForgeRegistries.BLOCKS.getValue(source.tillsTo());
            if (tilled != null && tilled != Blocks.AIR) {
                if (state.getValue(TYPE) == SlabType.DOUBLE) {
                    return tilled.defaultBlockState();
                }
                TerrainSlabBlock slab = SlabSources.slabFor(tilled);
                if (slab != null) {
                    return slab.defaultBlockState();
                }
            }
        }
        return super.getToolModifiedState(state, context, action, simulate);
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return spreadFrom.length > 0 || super.isRandomlyTicking(state);
    }

    /** Grass next to a dirt slab turns it into a grass slab, the same way grass spreads onto dirt. */
    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (spreadFrom.length == 0 || state.getValue(WATERLOGGED)) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            BlockPos from = pos.offset(random.nextInt(3) - 1, random.nextInt(5) - 1, random.nextInt(3) - 1);
            BlockState fromState = level.getBlockState(from);
            for (CoverSlabBlock cover : spreadFrom) {
                if (cover.spreads() && (fromState.is(cover.sourceBlock()) || fromState.is(cover))
                        && level.getMaxLocalRawBrightness(from.above()) >= 9) {
                    BlockState grown = cover.copyShape(state);
                    if (CoverSlabBlock.canStayCovered(grown, level, pos)) {
                        level.setBlockAndUpdate(pos, grown);
                    }
                    return;
                }
            }
        }
    }
}
