package com.solarbiscuit.terraslabs;

import com.mojang.serialization.Codec;
import com.solarbiscuit.terraslabs.breaking.HalfBreaking;
import com.solarbiscuit.terraslabs.client.TerraSlabsClient;
import com.solarbiscuit.terraslabs.legacy.LegacyConfigs;
import com.solarbiscuit.terraslabs.legacy.LegacyIds;
import com.solarbiscuit.terraslabs.mixed.MixedSlabBlock;
import com.solarbiscuit.terraslabs.mixed.MixedSlabBlockEntity;
import com.solarbiscuit.terraslabs.mixed.SlabMixing;
import com.solarbiscuit.terraslabs.pack.GeneratedContent;
import com.solarbiscuit.terraslabs.slab.SlabSources;
import com.solarbiscuit.terraslabs.slab.TerrainSlabBlock;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import com.solarbiscuit.terraslabs.world.GatedFeaturesModifier;
import com.solarbiscuit.terraslabs.world.TerrainSlabFeature;
import com.solarbiscuit.terraslabs.world.TerrainSlabMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(TerraSlabs.MOD_ID)
public final class TerraSlabs {
    public static final String MOD_ID = "terraslabs";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, MOD_ID);
    private static final DeferredRegister<Codec<? extends BiomeModifier>> BIOME_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, MOD_ID);

    public static final RegistryObject<MixedSlabBlock> MIXED_SLAB = BLOCKS.register("mixed_slab",
            () -> new MixedSlabBlock(BlockBehaviour.Properties.copy(Blocks.STONE).noLootTable()));
    public static final RegistryObject<MixedSlabBlock> MIXED_SLAB_TRANSLUCENT = BLOCKS.register("mixed_slab_translucent",
            () -> new MixedSlabBlock(BlockBehaviour.Properties.copy(Blocks.STONE).noLootTable().noOcclusion()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<MixedSlabBlockEntity>> MIXED_SLAB_ENTITY = BLOCK_ENTITIES.register("mixed_slab",
            () -> BlockEntityType.Builder.of(MixedSlabBlockEntity::new, MIXED_SLAB.get(), MIXED_SLAB_TRANSLUCENT.get()).build(null));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> TERRAIN_SLABS = FEATURES.register("terrain_slabs", TerrainSlabFeature::new);
    public static final RegistryObject<Codec<GatedFeaturesModifier>> GATED_FEATURES_CODEC = BIOME_MODIFIERS.register("gated_features",
            () -> GatedFeaturesModifier.CODEC);

    public TerraSlabs() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        FEATURES.register(modBus);
        BIOME_MODIFIERS.register(modBus);
        modBus.addListener(SlabSources::register);
        modBus.addListener(GeneratedContent::addPackFinders);
        modBus.addListener(TerraSlabs::addToCreativeTab);
        modBus.addListener(TerraSlabs::onConfig);
        modBus.addListener(TerraSlabs::onConfigReload);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(SlabSupport::initSlabFlags));
        modBus.addListener(LegacyConfigs::onConfigLoading);
        LegacyIds.init(modBus, MinecraftForge.EVENT_BUS);

        LegacyConfigs.migrateBeforeLoad();
        // config/SolConfig/terraslabs/ (SERVER: <world>/serverconfig/SolConfig/terraslabs/), like the other SolarBiscuit mods.
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, TerraSlabsConfig.COMMON_SPEC, TerraSlabsConfig.COMMON_FILE);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, TerraSlabsConfig.SERVER_SPEC, TerraSlabsConfig.SERVER_FILE);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, TerraSlabsConfig.CLIENT_SPEC, TerraSlabsConfig.CLIENT_FILE);

        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
        forgeBus.addListener((TagsUpdatedEvent event) -> SlabSupport.reclassify());
        forgeBus.addListener((ServerAboutToStartEvent event) -> TerrainSlabMap.rebuild());
        forgeBus.addListener((PlayerInteractEvent.RightClickBlock event) -> SlabMixing.onRightClickBlock(event));
        forgeBus.addListener((BlockEvent.BreakEvent event) -> HalfBreaking.onBreak(event));

        if (FMLEnvironment.dist.isClient()) {
            TerraSlabsClient.init(modBus);
        }
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            for (TerrainSlabBlock slab : SlabSources.registered()) {
                event.accept(slab);
            }
        }
    }

    // Lights/plants on slabs follow the synced server config, which loads after tags on a server start.
    private static void onConfig(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == TerraSlabsConfig.SERVER_SPEC) {
            reclassifyOnServerThread();
        }
    }

    private static void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == TerraSlabsConfig.SERVER_SPEC) {
            reclassifyOnServerThread();
        }
    }

    /**
     * Config events arrive on the config file watcher or network thread. While a server runs, reclassify between its
     * ticks rather than in the middle of one; otherwise (a client on a remote server) run here. reclassify is
     * synchronized either way.
     */
    private static void reclassifyOnServerThread() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && !server.isSameThread()) {
            server.execute(SlabSupport::reclassify);
        } else {
            SlabSupport.reclassify();
        }
    }
}
