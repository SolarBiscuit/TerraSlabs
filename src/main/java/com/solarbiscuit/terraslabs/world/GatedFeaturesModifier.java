package com.solarbiscuit.terraslabs.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.TerraSlabsConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

/**
 * forge:add_features with a config switch: when worldgen.enabled is off the feature is never added, so it costs nothing
 * at all. Which dimensions get slabs is decided per chunk by TerrainSlabFeature (worldgen.disabledDimensions), since a
 * biome does not know its dimension and modded dimensions often have no biome tag of their own.
 */
public record GatedFeaturesModifier(HolderSet<Biome> biomes, HolderSet<PlacedFeature> features, GenerationStep.Decoration step)
        implements BiomeModifier {
    public static final Codec<GatedFeaturesModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(GatedFeaturesModifier::biomes),
            PlacedFeature.LIST_CODEC.fieldOf("features").forGetter(GatedFeaturesModifier::features),
            GenerationStep.Decoration.CODEC.fieldOf("step").forGetter(GatedFeaturesModifier::step)
    ).apply(i, GatedFeaturesModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase == Phase.ADD && biomes.contains(biome) && TerraSlabsConfig.worldgenEnabled()) {
            for (Holder<PlacedFeature> feature : features) {
                builder.getGenerationSettings().addFeature(step, feature);
            }
        }
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return TerraSlabs.GATED_FEATURES_CODEC.get();
    }
}
