package com.solarbiscuit.terraslabs.support;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The level as seen by a block standing on (or hanging from) a slab: the slab's position reads as its full block,
 * so any block's own survival rule (vanilla or modded) can be asked "would you survive on the full block?".
 */
final class SubstitutingLevelReader implements LevelReader {
    private final LevelReader level;
    private final BlockPos replaced;
    private final BlockState replacement;

    SubstitutingLevelReader(LevelReader level, BlockPos replaced, BlockState replacement) {
        this.level = level;
        this.replaced = replaced.immutable();
        this.replacement = replacement;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return replaced.equals(pos) ? replacement : level.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return replaced.equals(pos) ? replacement.getFluidState() : level.getFluidState(pos);
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return replaced.equals(pos) ? null : level.getBlockEntity(pos);
    }

    @Nullable
    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
        return level.getChunk(x, z, status, load);
    }

    // The three-argument and shorter getChunk defaults in LevelReader ask for ChunkStatus.FULL. WorldGenRegion
    // overrides them to ask for EMPTY, because during worldgen no chunk in the region is FULL yet. Without these
    // overrides a canSurvive on a terrain slab during decoration asked the region for FULL, the region logged
    // "Requested chunk / Region bounds" and threw, and the vegetation feature doing the check was abandoned.
    @Override
    public ChunkAccess getChunk(int x, int z) {
        return level.getChunk(x, z);
    }

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status) {
        return level.getChunk(x, z, status);
    }

    @Override
    public ChunkAccess getChunk(BlockPos pos) {
        return level.getChunk(pos);
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return level.hasChunk(x, z);
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        return level.getHeight(type, x, z);
    }

    @Override
    public int getSkyDarken() {
        return level.getSkyDarken();
    }

    @Override
    public BiomeManager getBiomeManager() {
        return level.getBiomeManager();
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return level.getUncachedNoiseBiome(x, y, z);
    }

    @Override
    public boolean isClientSide() {
        return level.isClientSide();
    }

    @Override
    public int getSeaLevel() {
        return level.getSeaLevel();
    }

    @Override
    public DimensionType dimensionType() {
        return level.dimensionType();
    }

    @Override
    public RegistryAccess registryAccess() {
        return level.registryAccess();
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return level.enabledFeatures();
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return level.getShade(direction, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return level.getBlockTint(pos, resolver);
    }

    @Override
    public WorldBorder getWorldBorder() {
        return level.getWorldBorder();
    }

    @Nullable
    @Override
    public BlockGetter getChunkForCollisions(int x, int z) {
        return level.getChunkForCollisions(x, z);
    }

    @Override
    public List<VoxelShape> getEntityCollisions(@Nullable Entity entity, AABB area) {
        return level.getEntityCollisions(entity, area);
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return level.getMinBuildHeight();
    }
}
