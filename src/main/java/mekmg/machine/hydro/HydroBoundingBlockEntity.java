package mekmg.machine.hydro;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

public final class HydroBoundingBlockEntity extends BlockEntity {
    BlockPos base;
    private UUID link;
    boolean drop = true;

    public HydroBoundingBlockEntity(BlockPos pos, BlockState state) {
        super(HydroRegistry.BOUNDING_BE.get(), pos, state);
    }

    void connect(HydroGeneratorBlockEntity machine) {
        base = machine.getBlockPos();
        link = machine.id;
        setChanged();
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            if (worldPosition.equals(machine.outputPos())) level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    void unlink() { link = null; }

    boolean matches(HydroGeneratorBlockEntity machine) {
        return !isRemoved() && machine.getLevel() == level && machine.tier == HydroTier.LARGE
                && (level.isClientSide || machine.id.equals(link)) && machine.getBlockPos().equals(base)
                && machine.front() == getBlockState().getValue(HydroBlock.FACING)
                && getBlockState().getValue(HydroBoundingBlock.CENTER) ==
                   (worldPosition.getX() == base.getX() && worldPosition.getZ() == base.getZ() && worldPosition.getY() == base.getY() + 1);
    }

    HydroGeneratorBlockEntity machine() {
        return base != null && level.isLoaded(base) && level.getBlockEntity(base) instanceof HydroGeneratorBlockEntity g
                && matches(g) && !g.removing ? g : null;
    }

    void broken(ServerLevel server) {
        if (link == null || base == null) return;
        if (!server.isLoaded(base)) HydroIndex.get(server).defer(base, link, drop);
        else if (machine() != null) server.destroyBlock(base, drop);
        unlink();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    void verify(ServerLevel server) {
        if (base != null && !server.isLoaded(base)) {
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 20);
        } else if (machine() == null) {
            unlink();
            server.removeBlock(worldPosition, false);
        }
    }

    @Nullable
    public IEnergyStorage getEnergyCapability(@Nullable Direction side) {
        var g = level == null || isRemoved() ? null : machine();
        return g == null ? null : g.port(side, worldPosition);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (base != null && link != null) {
            tag.putLong("Base", base.asLong());
            tag.putUUID("Link", link);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        base = tag.contains("Base") ? BlockPos.of(tag.getLong("Base")) : null;
        link = tag.hasUUID("Link") ? tag.getUUID("Link") : null;
    }
}
