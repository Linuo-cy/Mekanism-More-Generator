package mekmg.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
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
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
            if (!level.isClientSide) {
                BlockState state = getBlockState();
                level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            }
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

    @Nullable
    public IEnergyStorage getEnergyCapability(@Nullable Direction side) {
        OsmoticGeneratorBlockEntity machine = getMainMachine();
        return machine != null && mainPos != null
                ? machine.getOffsetEnergyCapability(side, worldPosition.subtract(mainPos))
                : null;
    }

    @Nullable
    public IFluidHandler getFluidCapability(@Nullable Direction side) {
        OsmoticGeneratorBlockEntity machine = getMainMachine();
        return machine != null && mainPos != null
                ? machine.getOffsetFluidCapability(side, worldPosition.subtract(mainPos))
                : null;
    }

    @Nullable
    public IItemHandler getItemCapability(@Nullable Direction side) {
        OsmoticGeneratorBlockEntity machine = getMainMachine();
        return machine != null && mainPos != null
                ? machine.getOffsetItemCapability(side, worldPosition.subtract(mainPos))
                : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (mainPos != null) {
            tag.putLong(TAG_MAIN, mainPos.asLong());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains(TAG_MAIN)) {
            mainPos = BlockPos.of(tag.getLong(TAG_MAIN));
        } else {
            mainPos = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (mainPos != null) {
            tag.putLong(TAG_MAIN, mainPos.asLong());
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        loadAdditional(tag, lookupProvider);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider lookupProvider) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            handleUpdateTag(tag, lookupProvider);
        }
    }
}
