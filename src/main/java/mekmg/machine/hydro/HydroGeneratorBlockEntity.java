package mekmg.machine.hydro;

import java.util.UUID;
import mekmg.MekMGDataComponents;
import mekmg.item.RotorItem;
import mekmg.machine.RunControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

public final class HydroGeneratorBlockEntity extends BlockEntity implements MenuProvider {
    public final HydroTier tier;
    UUID id = UUID.randomUUID();
    private int energy, generation, transferred;
    private long transferTick = Long.MIN_VALUE;
    private boolean pushing;
    private HydroBoundingBlockEntity[] shell;
    boolean removing;
    public final RunControl control = new RunControl(this, null);
    HydroStatus status = HydroStatus.NO_SHAFT;
    private final IEnergyStorage output = new Output();

    public HydroGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(HydroRegistry.GENERATOR_BE.get(), pos, state);
        tier = ((HydroBlock) state.getBlock()).tier;
    }

    Direction front() { return getBlockState().getValue(HydroBlock.FACING); }
    public BlockPos shaftPos() { return tier.axis(worldPosition, front()); }
    public BlockPos outputPos() { return tier.port(worldPosition, front()); }
    public int energy() { return energy; }
    public int generation() { return generation; }

    DriveShaftBlockEntity shaft() {
        BlockPos axis = shaftPos();
        return level.isLoaded(axis) && level.getBlockEntity(axis) instanceof DriveShaftBlockEntity s && s.matches(this) ? s : null;
    }

    HydroStatus structure(ServerLevel server) {
        if (tier == HydroTier.SMALL) return null;
        // The four corners cover every chunk a 3x3 footprint can touch. Never retain unloaded proxies.
        if (!server.hasChunksAt(worldPosition.offset(-1, 0, -1), worldPosition.offset(1, 2, 1))) {
            shell = null;
            return HydroStatus.WAITING;
        }
        if (shell == null) shell = new HydroBoundingBlockEntity[HydroTier.SHELL.size()];
        for (int i = 0; i < shell.length; i++) {
            var part = shell[i];
            if (part == null || part.isRemoved()) {
                BlockPos p = worldPosition.offset(HydroTier.SHELL.get(i));
                if (!(server.getBlockEntity(p) instanceof HydroBoundingBlockEntity current)) {
                    shell[i] = null;
                    return HydroStatus.STRUCTURE;
                }
                shell[i] = part = current;
            }
            if (!part.matches(this)) return HydroStatus.STRUCTURE;
        }
        return null;
    }

    // A broken part normally removes the controller. Only repair genuinely empty cells after a partial save.
    private void repair(ServerLevel server) {
        for (BlockPos offset : HydroTier.SHELL) {
            BlockPos p = worldPosition.offset(offset);
            if (!server.isLoaded(p) || !server.isInWorldBounds(p) || !server.getWorldBorder().isWithinBounds(p)) return;
            if (server.getBlockEntity(p) instanceof HydroBoundingBlockEntity part && part.matches(this)) continue;
            if (!server.isEmptyBlock(p) || !server.isUnobstructed(null, mekmg.machine.LargeMachineShapes.HYDRO.at(front(), offset)
                    .move(p.getX(), p.getY(), p.getZ()))) return;
        }
        for (BlockPos offset : HydroTier.SHELL) {
            BlockPos p = worldPosition.offset(offset);
            if (server.isEmptyBlock(p)) HydroBlockItem.placePart(server, this, p);
        }
    }

    void dismantle(ServerLevel server) {
        removing = true;
        var s = shaft();
        if (s != null) server.destroyBlock(s.getBlockPos(), true);
        if (tier == HydroTier.LARGE) {
            for (BlockPos offset : HydroTier.SHELL) {
                BlockPos p = worldPosition.offset(offset);
                if (server.isLoaded(p) && server.getBlockState(p).is(HydroRegistry.BOUNDING.get())
                        && server.getBlockEntity(p) instanceof HydroBoundingBlockEntity part && part.matches(this)) {
                    part.unlink();
                    server.removeBlock(p, false);
                }
            }
        }
    }

    public void tick(ServerLevel server) {
        if (removing || HydroIndex.get(server).removePending(server, worldPosition, id)) return;
        generation = 0;
        var shaft = shaft();
        status = structure(server);
        if (status == HydroStatus.STRUCTURE && (server.getGameTime() + worldPosition.hashCode()) % 20 == 0) {
            repair(server);
            status = structure(server);
        }
        if (status == null) {
            if (!server.isLoaded(shaftPos())) status = HydroStatus.WAITING;
            else if (shaft == null) status = HydroStatus.NO_SHAFT;
            else if (!shaft.installed()) status = HydroStatus.NO_ROTOR;
            else if (!(shaft.rotor().getItem() instanceof RotorItem r) || r.tier != tier) status = HydroStatus.STRUCTURE;
            else {
                status = shaft.check(server, false);
                if (status == HydroStatus.RUNNING) {
                    if (control.paused()) status = HydroStatus.PAUSED;
                    else if (energy >= tier.capacity()) status = HydroStatus.FULL;
                    else {
                        var result = r.generate(shaft.rotor(), shaft.water.weight(), tier.capacity() - energy, shaft.advanceSpeed(true));
                        generation = result.display();
                        energy += result.energy();
                        server.blockEntityChanged(shaft.getBlockPos());
                        if (result.energy() > 0) server.blockEntityChanged(worldPosition);
                        if (r.remaining(shaft.rotor()) == 0) {
                            shaft.detach(server);
                            status = HydroStatus.EXHAUSTED;
                        }
                    }
                }
            }
        }
        if (shaft != null) {
            if (status != HydroStatus.RUNNING) shaft.advanceSpeed(false);
            shaft.motion(status == HydroStatus.BLOCKED ? -1 : shaft.speedPercent());
        }
        push(server);
    }

    int threshold() { return tier.cells * HydroConfig.THRESHOLD.get(); }

    private int available() {
        if (level == null || level.isClientSide || removing || isRemoved() || pushing) return 0;
        if (tier == HydroTier.LARGE) {
            BlockPos p = outputPos();
            if (!level.isLoaded(p) || !(level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part && part.matches(this))) return 0;
        }
        if (transferTick != level.getGameTime()) {
            transferTick = level.getGameTime();
            transferred = 0;
        }
        return Math.min(energy, Math.max(0, 2 * tier.power() - transferred));
    }

    private void debit(int amount) {
        if (amount <= 0) return;
        transferred += amount;
        energy -= amount;
        level.blockEntityChanged(worldPosition);
    }

    private void push(ServerLevel server) {
        if (energy <= 0) return;
        BlockPos port = outputPos(), receiver = port.relative(front().getOpposite());
        if (!server.isLoaded(port) || !server.isLoaded(receiver)) return;
        if (tier == HydroTier.LARGE && !(server.getBlockEntity(port) instanceof HydroBoundingBlockEntity b && b.matches(this))) return;
        IEnergyStorage target = server.getCapability(Capabilities.EnergyStorage.BLOCK, receiver, front());
        if (target == null || !target.canReceive()) return;
        int offer = available();
        if (offer <= 0) return;
        pushing = true;
        try {
            debit(Math.min(offer, target.receiveEnergy(offer, false)));
        } finally {
            pushing = false;
        }
    }

    private final class Output implements IEnergyStorage {
        @Override public int receiveEnergy(int max, boolean simulate) { return 0; }
        @Override public int extractEnergy(int max, boolean simulate) {
            int amount = Math.min(available(), Math.max(0, max));
            if (!simulate) debit(amount);
            return amount;
        }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return Math.max(energy, tier.capacity()); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    }

    @Nullable
    IEnergyStorage port(@Nullable Direction side, BlockPos pos) {
        return side == front().getOpposite() && outputPos().equals(pos)
                && !isRemoved() && !removing ? output : null;
    }

    @Nullable
    public IEnergyStorage getEnergyCapability(@Nullable Direction side) {
        return port(side, worldPosition);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (energy > 0) {
            components.set(MekMGDataComponents.STORED_ENERGY.get(), energy);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        Integer stored = input.get(MekMGDataComponents.STORED_ENERGY.get());
        if (stored != null) {
            energy = Math.max(0, stored);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID("Link", id);
        tag.putInt("Energy", energy);
        control.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("Link")) id = tag.getUUID("Link");
        energy = Math.max(0, tag.getInt("Energy"));
        control.load(tag);
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public HydroGeneratorMenu createMenu(int id, Inventory inventory, Player player) {
        return new HydroGeneratorMenu(id, inventory, worldPosition);
    }
}
