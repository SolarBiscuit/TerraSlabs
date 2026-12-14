package com.solarbiscuit.terraslabs.mixed;

import com.solarbiscuit.terraslabs.TerraSlabs;
import com.solarbiscuit.terraslabs.legacy.LegacyIds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/**
 * The two single slabs of a mixed slab. Both halves live in one immutable record behind a volatile field: they are
 * written on the main thread and read by chunk-meshing threads (block colours, model data), which must never see the
 * new bottom with the old top.
 */
public class MixedSlabBlockEntity extends BlockEntity {
    public static final ModelProperty<BlockState> BOTTOM = new ModelProperty<>();
    public static final ModelProperty<BlockState> TOP = new ModelProperty<>();

    private record Halves(BlockState bottom, BlockState top) {
    }

    private static final Halves EMPTY = new Halves(Blocks.AIR.defaultBlockState(), Blocks.AIR.defaultBlockState());

    private volatile Halves halves = EMPTY;

    public MixedSlabBlockEntity(BlockPos pos, BlockState state) {
        super(TerraSlabs.MIXED_SLAB_ENTITY.get(), pos, state);
    }

    public BlockState bottom() {
        return halves.bottom;
    }

    public BlockState top() {
        return halves.top;
    }

    public BlockState half(boolean upper) {
        Halves h = halves;
        return upper ? h.top : h.bottom;
    }

    public void setHalves(BlockState bottom, BlockState top) {
        this.halves = new Halves(bottom, top);
        setChanged();
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        Halves h = halves;
        tag.put("bottom", NbtUtils.writeBlockState(h.bottom));
        tag.put("top", NbtUtils.writeBlockState(h.top));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        // upgradeStateTag: halves saved by RatSlabs (before 0.4.0) name ratslabs blocks.
        halves = new Halves(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), LegacyIds.upgradeStateTag(tag.getCompound("bottom"))),
                NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), LegacyIds.upgradeStateTag(tag.getCompound("top"))));
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet) {
        CompoundTag tag = packet.getTag();
        if (tag != null) {
            load(tag);
        }
    }

    @Override
    public ModelData getModelData() {
        Halves h = halves;
        return ModelData.builder().with(BOTTOM, h.bottom).with(TOP, h.top).build();
    }
}
