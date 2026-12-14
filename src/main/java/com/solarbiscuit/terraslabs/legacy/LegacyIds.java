package com.solarbiscuit.terraslabs.legacy;

import com.mojang.logging.LogUtils;
import com.solarbiscuit.terraslabs.TerraSlabs;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryManager;
import org.slf4j.Logger;

import java.util.List;

/**
 * Keeps worlds from before 0.4.0, when the mod was called RatSlabs (mod id "ratslabs"), loading with every slab intact.
 *
 * <p>Every terraslabs block, item and block entity type gets a registry alias from its old ratslabs id. Chunk palettes,
 * item stacks, block entities, commands and datapacks look ids up by name, and by-name lookups follow aliases. A
 * MissingMappingsEvent remap covers a saved registry snapshot that still lists the old ids. Block states written with
 * NbtUtils (the halves of a mixed slab) are looked up by ResourceKey, which ignores aliases: those go through
 * {@link #upgradeStateTag}.
 */
public final class LegacyIds {
    public static final String LEGACY_ID = "ratslabs";
    private static final String LEGACY_PREFIX = LEGACY_ID + ":";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<ResourceKey<? extends Registry<?>>> ALIASED = List.of(
            ForgeRegistries.Keys.BLOCKS, ForgeRegistries.Keys.ITEMS, ForgeRegistries.Keys.BLOCK_ENTITY_TYPES);

    private LegacyIds() {
    }

    public static void init(IEventBus modBus, IEventBus forgeBus) {
        // LOWEST: after the DeferredRegisters and SlabSources have registered everything.
        modBus.addListener(EventPriority.LOWEST, LegacyIds::addAliases);
        forgeBus.addListener(LegacyIds::onMissingMappings);
    }

    private static void addAliases(RegisterEvent event) {
        if (!ALIASED.contains(event.getRegistryKey())) {
            return;
        }
        ForgeRegistry<?> registry = RegistryManager.ACTIVE.getRegistry(event.getRegistryKey().location());
        if (registry == null) {
            return;
        }
        int count = 0;
        for (ResourceLocation id : registry.getKeys()) {
            if (id.getNamespace().equals(TerraSlabs.MOD_ID)) {
                registry.addAlias(new ResourceLocation(LEGACY_ID, id.getPath()), id);
                count++;
            }
        }
        LOGGER.debug("TerraSlabs: {} legacy ratslabs aliases in {}", count, event.getRegistryKey().location());
    }

    private static void onMissingMappings(MissingMappingsEvent event) {
        remap(event, ForgeRegistries.Keys.BLOCKS, ForgeRegistries.BLOCKS);
        remap(event, ForgeRegistries.Keys.ITEMS, ForgeRegistries.ITEMS);
        remap(event, ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, ForgeRegistries.BLOCK_ENTITY_TYPES);
    }

    private static <T> void remap(MissingMappingsEvent event, ResourceKey<? extends Registry<T>> key, IForgeRegistry<T> registry) {
        for (MissingMappingsEvent.Mapping<T> mapping : event.getMappings(key, LEGACY_ID)) {
            ResourceLocation renamed = new ResourceLocation(TerraSlabs.MOD_ID, mapping.getKey().getPath());
            if (registry.containsKey(renamed)) {
                mapping.remap(registry.getValue(renamed));
            }
        }
    }

    /** A block state tag (NbtUtils format) with a ratslabs block name renamed to terraslabs; other tags are returned as-is. */
    public static CompoundTag upgradeStateTag(CompoundTag state) {
        String name = state.getString("Name");
        if (!name.startsWith(LEGACY_PREFIX)) {
            return state;
        }
        CompoundTag copy = state.copy();
        copy.putString("Name", TerraSlabs.MOD_ID + ":" + name.substring(LEGACY_PREFIX.length()));
        return copy;
    }
}
