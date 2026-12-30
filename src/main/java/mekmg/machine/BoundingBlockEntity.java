package mekmg.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Stores the position of the main machine block for an invisible bounding block. */
public class BoundingBlockEntity extends BlockEntity {

    private static final String TAG_MAIN = "MainPos";

    @Nullable
    private BlockPos mainPos;

    public BoundingBlockEntity(BlockPos pos, BlockState state) {
        super(MekMGMachines.OSMOTIC_BOUNDING_BE.get(), pos, state);
    }

    @Nullable
    public BlockPos getMainPos() {
        return mainPos;
    }

    public void setMainPos(@Nullable BlockPos mainPos) {
        this.mainPos = mainPos != null ? mainPos.immutable() : null;
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Nullable
    public OsmoticGeneratorBlockEntity getMainMachine() {
        if (level == null || mainPos == null || mainPos.equals(worldPosition)) {
            return null;
        }
        if (!level.isInWorldBounds(mainPos) || !level.isLoaded(mainPos)) {
            return null;
        }
        if (!level.getBlockState(mainPos).is(MekMGMachines.LARGE_OSMOTIC_GENERATOR.get())) {
            return null;
        }
        return level.getBlockEntity(mainPos) instanceof OsmoticGeneratorBlockEntity machine ? machine : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (mainPos != null) {
            tag.putLong(TAG_MAIN, mainPos.asLong());
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains(TAG_MAIN)) {
            mainPos = BlockPos.of(tag.getLong(TAG_MAIN));
        } else {
            mainPos = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        if (mainPos != null) {
            tag.putLong(TAG_MAIN, mainPos.asLong());
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        load(tag);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            handleUpdateTag(tag);
        }
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        OsmoticGeneratorBlockEntity machine = getMainMachine();
        if (machine != null && mainPos != null) {
            return machine.getOffsetCapability(cap, side, worldPosition.subtract(mainPos));
        }
        return super.getCapability(cap, side);
    }
}
