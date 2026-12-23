package com.solarbiscuit.terraslabs.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import com.solarbiscuit.terraslabs.breaking.HalfBreaking;
import com.solarbiscuit.terraslabs.mixed.MixedSlabBlock;
import com.solarbiscuit.terraslabs.mixed.MixedSlabBlockEntity;
import com.solarbiscuit.terraslabs.slab.SlabSources;
import com.solarbiscuit.terraslabs.slab.TerrainSlabBlock;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

public final class TerraSlabsClient {
    private TerraSlabsClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(TerraSlabsClient::onModifyBakingResult);
        modBus.addListener(TerraSlabsClient::onBlockColors);
        modBus.addListener(TerraSlabsClient::onItemColors);
        MinecraftForge.EVENT_BUS.addListener(TerraSlabsClient::onHighlight);
        SlabSupport.setFullView(TerraSlabsClient::fullView);
        // A reclassify that changes which blocks are offset (config reload, a datapack changing the tags) must re-mesh
        // loaded chunks, or they keep the old offsets until something else rebuilds them. Runs on the render thread.
        SlabSupport.setChangeListener(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(() -> {
                if (minecraft.level != null) {
                    minecraft.levelRenderer.allChanged();
                }
            });
        });
    }

    /** Sodium forks' mesher views: WorldSlice and the wrapper generated around it. */
    private static final ClassValue<Boolean> BOUNDED_VIEW = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return type.getName().contains("WorldSlice");
        }
    };

    private static BlockGetter fullView(BlockGetter level) {
        ClientLevel full = Minecraft.getInstance().level;
        return full != null && BOUNDED_VIEW.get(level.getClass()) ? full : level;
    }

    private static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, BakedModel> models = event.getModels();
        for (TerrainSlabBlock slab : SlabSources.registered()) {
            Map<BlockState, BakedModel> byShape = new HashMap<>();
            // The item draws the default state (a plain bottom slab). Taking the first bottom state in the list would
            // pick a snowy one for grass, mycelium and podzol, whose snow-covered cap has no grass tint.
            BlockState itemState = slab.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false);
            BakedModel item = null;
            for (BlockState state : slab.getStateDefinition().getPossibleStates()) {
                BlockState source = slab.sourceState(state);
                BakedModel sourceModel = models.get(BlockModelShaper.stateToModelLocation(source));
                if (sourceModel == null) {
                    continue;
                }
                SlabType type = state.getValue(BlockStateProperties.SLAB_TYPE);
                BlockState key = state.setValue(BlockStateProperties.WATERLOGGED, false);
                BakedModel model = byShape.computeIfAbsent(key, k -> new DerivedSlabModel(sourceModel, source, type, slab.source().cover()));
                models.put(BlockModelShaper.stateToModelLocation(state), model);
                if (key == itemState || (item == null && type == SlabType.BOTTOM)) {
                    item = model;
                }
            }
            if (item != null) {
                models.put(new ModelResourceLocation(ForgeRegistries.BLOCKS.getKey(slab), "inventory"), item);
            }
        }
        // Every rail (vanilla or modded) gets a wrapper that lowers and slopes it next to slabs, and redstone dust one
        // that draws its climbing pieces at half-block steps.
        for (Block block : ForgeRegistries.BLOCKS) {
            if (block instanceof BaseRailBlock || block instanceof RedStoneWireBlock) {
                boolean rail = block instanceof BaseRailBlock;
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                    BakedModel model = models.get(location);
                    if (model != null && !(model instanceof RailRampModel) && !(model instanceof RedstoneStepModel)) {
                        models.put(location, rail ? new RailRampModel(model) : new RedstoneStepModel(model));
                    }
                }
            }
        }
        for (Block mixed : new Block[]{TerraSlabs.MIXED_SLAB.get(), TerraSlabs.MIXED_SLAB_TRANSLUCENT.get()}) {
            for (BlockState state : mixed.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel placeholder = models.get(location);
                if (placeholder != null) {
                    models.put(location, new MixedSlabModel(placeholder));
                }
            }
        }
    }

    private static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        BlockColors colors = event.getBlockColors();
        for (TerrainSlabBlock slab : SlabSources.registered()) {
            event.register((state, level, pos, tint) -> colors.getColor(slab.sourceState(state), level, pos, tint), slab);
        }
        event.register((state, level, pos, tint) -> {
            if (level == null || pos == null || !(level.getBlockEntity(pos) instanceof MixedSlabBlockEntity be)) {
                return -1;
            }
            boolean top = tint >= MixedSlabModel.TOP_TINT;
            return colors.getColor(be.half(top), level, pos, top ? tint - MixedSlabModel.TOP_TINT : tint);
        }, TerraSlabs.MIXED_SLAB.get(), TerraSlabs.MIXED_SLAB_TRANSLUCENT.get());
    }

    private static void onItemColors(RegisterColorHandlersEvent.Item event) {
        ItemColors colors = event.getItemColors();
        BlockColors blockColors = event.getBlockColors();
        for (TerrainSlabBlock slab : SlabSources.registered()) {
            ItemStack source = new ItemStack(slab.sourceBlock());
            BlockState sourceState = slab.sourceState(slab.defaultBlockState());
            // Some mods tint their grass only as a block (their item has its own texture): fall back to the block's
            // colour without a world, which for biome-tinted blocks is the default (plains) colour.
            boolean[] needsWorld = {false};
            event.register((stack, tint) -> {
                int color = source.isEmpty() ? -1 : colors.getColor(source, tint);
                if (color == -1 && tint >= 0 && !needsWorld[0]) {
                    try {
                        color = blockColors.getColor(sourceState, null, null, tint);
                    } catch (RuntimeException e) {
                        needsWorld[0] = true; // its colour provider can't run without a world; stay untinted
                        color = -1;
                    }
                }
                return color;
            }, slab);
        }
    }

    /** Outline only the half of a double slab that will break. */
    private static void onHighlight(RenderHighlightEvent.Block event) {
        Player player = Minecraft.getInstance().player;
        if (player == null || !TerraSlabsConfig.getOr(TerraSlabsConfig.HIGHLIGHT_HALF::get, true) || !HalfBreaking.modeAllows(player)) {
            return;
        }
        BlockHitResult hit = event.getTarget();
        BlockPos pos = hit.getBlockPos();
        BlockState state = player.level().getBlockState(pos);
        boolean isDouble = state.getBlock() instanceof MixedSlabBlock
                || (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE);
        if (!isDouble) {
            return;
        }
        boolean top = hit.getDirection() == Direction.UP || (hit.getDirection() != Direction.DOWN && hit.getLocation().y - pos.getY() > 0.5);
        Vec3 camera = event.getCamera().getPosition();
        AABB box = new AABB(0, top ? 0.5 : 0, 0, 1, top ? 1 : 0.5, 1)
                .move(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z).inflate(0.002);
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(event.getPoseStack(), lines, box, 0.0F, 0.0F, 0.0F, 0.4F);
        event.setCanceled(true);
    }
}
