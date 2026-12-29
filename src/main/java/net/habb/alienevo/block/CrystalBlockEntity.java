package net.habb.alienevo.block;

import net.habb.alienevo.registry.ContentRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Holds the six crystal colours and breaks the block 250 ticks after it appears. */
public class CrystalBlockEntity extends BlockEntity {
    private static final int LIFETIME = 250;

    private CompoundTag data = new CompoundTag();
    private int age;

    public CrystalBlockEntity(BlockPos pos, BlockState state) {
        super(ContentRegistry.CRYSTAL_ENTITY.get(), pos, state);
    }

    public int color(int index) {
        return this.data.getIntOr("Color" + index, 0xFFFFFF);
    }

    public void setColors(int[] colors) {
        for (int i = 0; i < colors.length; i++) {
            this.data.putInt("Color" + i, colors[i]);
        }
        setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    static void tick(Level level, BlockPos pos, BlockState state, CrystalBlockEntity crystal) {
        if (++crystal.age == LIFETIME) {
            level.destroyBlock(pos, false);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.data = input.read("data", CompoundTag.CODEC).orElseGet(CompoundTag::new);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("data", CompoundTag.CODEC, this.data);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
