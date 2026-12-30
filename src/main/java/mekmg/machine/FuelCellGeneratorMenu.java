package mekmg.machine;

import mekanism.api.MekanismAPI;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasStack;
import mekmg.MekMG;
import mekmg.network.PacketSyncFuelCellData;
import mekmg.network.PacketSyncFuelCellSideConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.IForgeRegistry;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public class FuelCellGeneratorMenu extends AbstractContainerMenu {
    static final int MEMBRANE_X = 56;
    static final int MEMBRANE_Y = 53;


    public final FuelCellGeneratorBlockEntity blockEntity;
    private final @Nullable ServerPlayer serverPlayer;

    private int energy;
    private int energyCapacity;
    private @Nullable ResourceLocation fuelGasId;
    private long fuelAmount;
    private long oxygenAmount;
    private long tankCapacity;
    private int progress;
    private int cycleTicks;
    private int generationFe;
    private boolean membraneLocked;
    private FuelCellGeneratorBlockEntity.Status status;

    private int lastEnergy;
    private int lastEnergyCapacity;
    private @Nullable ResourceLocation lastFuelGasId;
    private long lastFuelAmount;
    private long lastOxygenAmount;
    private long lastTankCapacity;
    private int lastProgress;
    private int lastCycleTicks;
    private int lastGenerationFe;
    private boolean lastMembraneLocked;
    private FuelCellGeneratorBlockEntity.Status lastStatus;
    private boolean syncedOnce;

    public FuelCellGeneratorMenu(int id, Inventory inv, FuelCellGeneratorBlockEntity blockEntity) {
        super(MekMGMachines.FUEL_CELL_GENERATOR_MENU.get(), id);
        this.blockEntity = blockEntity;
        this.serverPlayer = inv.player instanceof ServerPlayer sp ? sp : null;

        this.energy = blockEntity.getEnergyStored();
        this.energyCapacity = blockEntity.getEnergyCapacity();
        this.fuelGasId = currentFuelId(blockEntity.getFuelStack());
        this.fuelAmount = blockEntity.getFuelAmount();
        this.oxygenAmount = blockEntity.getOxygenAmount();
        this.tankCapacity = blockEntity.getTankCapacity();
        this.progress = blockEntity.getProgress();
        this.cycleTicks = blockEntity.getCycleTicks();
        this.generationFe = blockEntity.getCurrentGenerationFe();
        this.membraneLocked = blockEntity.isMembraneLocked();
        this.status = blockEntity.getStatus();

        // Slot 0: membrane slot (max stack 1, locked while active/paused)
        addSlot(new SlotItemHandler(blockEntity.itemHandler, 0, MEMBRANE_X, MEMBRANE_Y) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return !isMembraneLocked() && blockEntity.isMembrane(stack) && super.mayPlace(stack);
            }

            @Override
            public boolean mayPickup(Player playerIn) {
                return !isMembraneLocked() && super.mayPickup(playerIn);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public int getMaxStackSize(@NotNull ItemStack stack) {
                return 1;
            }
        });

        // Player inventory (matches MekanismContainer: BASE_Y_OFFSET = 84, hotbar = 142)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, 142));
        }
    }

    public FuelCellGeneratorMenu(int id, Inventory inv, FriendlyByteBuf extraData) {
        this(id, inv, getBlockEntity(inv, extraData));
    }

    private static FuelCellGeneratorBlockEntity getBlockEntity(Inventory inv, FriendlyByteBuf extraData) {
        BlockPos pos = extraData.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof FuelCellGeneratorBlockEntity generator) {
            return generator;
        }
        throw new IllegalStateException("Expected FuelCellGeneratorBlockEntity at " + pos + ", found: " + be);
    }

    @Nullable
    private static ResourceLocation currentFuelId(GasStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return stack.getType().getRegistryName();
    }

    public int getEnergy() {
        return energy;
    }

    public int getEnergyCapacity() {
        return energyCapacity;
    }

    @Nullable
    public Gas getFuelGas() {
        if (fuelGasId == null) {
            return null;
        }
        IForgeRegistry<Gas> registry = MekanismAPI.gasRegistry();
        if (registry == null) {
            return null;
        }
        Gas gas = registry.getValue(fuelGasId);
        return gas == null || gas.isEmptyType() ? null : gas;
    }

    public long getFuelAmount() {
        return fuelAmount;
    }

    public long getOxygenAmount() {
        return oxygenAmount;
    }

    public long getTankCapacity() {
        return tankCapacity;
    }

    public int getProgress() {
        return progress;
    }

    public int getCycleTicks() {
        return cycleTicks;
    }

    public int getGenerationFe() {
        return generationFe;
    }

    public boolean isMembraneLocked() {
        if (serverPlayer != null) {
            return blockEntity.isMembraneLocked();
        }
        return membraneLocked;
    }

    public FuelCellGeneratorBlockEntity.Status getStatus() {
        return status;
    }

    public void applySyncedData(int energy, int energyCapacity, @Nullable ResourceLocation fuelGasId,
                                long fuelAmount, long oxygenAmount, long tankCapacity,
                                int progress, int cycleTicks, int generationFe,
                                boolean membraneLocked, FuelCellGeneratorBlockEntity.Status status) {
        this.energy = energy;
        this.energyCapacity = energyCapacity;
        this.fuelGasId = fuelGasId;
        this.fuelAmount = fuelAmount;
        this.oxygenAmount = oxygenAmount;
        this.tankCapacity = tankCapacity;
        this.progress = progress;
        this.cycleTicks = cycleTicks;
        this.generationFe = generationFe;
        this.membraneLocked = membraneLocked;
        this.status = status;
    }

    @Override
    public void sendAllDataToRemote() {
        super.sendAllDataToRemote();
        if (serverPlayer != null) {
            MekMG.NETWORK.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new PacketSyncFuelCellSideConfig(blockEntity.getBlockPos(), blockEntity.flattenSideConfig()));
            sendMachineDataToClient();
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (serverPlayer == null) {
            return;
        }
        int curEnergy = blockEntity.getEnergyStored();
        int curEnergyCapacity = blockEntity.getEnergyCapacity();
        ResourceLocation curFuelGasId = currentFuelId(blockEntity.getFuelStack());
        long curFuelAmount = blockEntity.getFuelAmount();
        long curOxygenAmount = blockEntity.getOxygenAmount();
        long curTankCapacity = blockEntity.getTankCapacity();
        int curProgress = blockEntity.getProgress();
        int curCycleTicks = blockEntity.getCycleTicks();
        int curGenerationFe = blockEntity.getCurrentGenerationFe();
        boolean curMembraneLocked = blockEntity.isMembraneLocked();
        FuelCellGeneratorBlockEntity.Status curStatus = blockEntity.getStatus();

        if (!syncedOnce
                || curEnergy != lastEnergy
                || curEnergyCapacity != lastEnergyCapacity
                || !Objects.equals(curFuelGasId, lastFuelGasId)
                || curFuelAmount != lastFuelAmount
                || curOxygenAmount != lastOxygenAmount
                || curTankCapacity != lastTankCapacity
                || curProgress != lastProgress
                || curCycleTicks != lastCycleTicks
                || curGenerationFe != lastGenerationFe
                || curMembraneLocked != lastMembraneLocked
                || curStatus != lastStatus) {
            sendMachineDataToClient(curEnergy, curEnergyCapacity, curFuelGasId, curFuelAmount, curOxygenAmount,
                    curTankCapacity, curProgress, curCycleTicks, curGenerationFe, curMembraneLocked, curStatus);
        }
    }

    private void sendMachineDataToClient() {
        sendMachineDataToClient(
                blockEntity.getEnergyStored(),
                blockEntity.getEnergyCapacity(),
                currentFuelId(blockEntity.getFuelStack()),
                blockEntity.getFuelAmount(),
                blockEntity.getOxygenAmount(),
                blockEntity.getTankCapacity(),
                blockEntity.getProgress(),
                blockEntity.getCycleTicks(),
                blockEntity.getCurrentGenerationFe(),
                blockEntity.isMembraneLocked(),
                blockEntity.getStatus()
        );
    }

    private void sendMachineDataToClient(int curEnergy, int curEnergyCapacity, @Nullable ResourceLocation curFuelGasId,
                                         long curFuelAmount, long curOxygenAmount, long curTankCapacity,
                                         int curProgress, int curCycleTicks, int curGenerationFe,
                                         boolean curMembraneLocked, FuelCellGeneratorBlockEntity.Status curStatus) {
        if (serverPlayer == null) {
            return;
        }
        this.energy = curEnergy;
        this.energyCapacity = curEnergyCapacity;
        this.fuelGasId = curFuelGasId;
        this.fuelAmount = curFuelAmount;
        this.oxygenAmount = curOxygenAmount;
        this.tankCapacity = curTankCapacity;
        this.progress = curProgress;
        this.cycleTicks = curCycleTicks;
        this.generationFe = curGenerationFe;
        this.membraneLocked = curMembraneLocked;
        this.status = curStatus;

        this.lastEnergy = curEnergy;
        this.lastEnergyCapacity = curEnergyCapacity;
        this.lastFuelGasId = curFuelGasId;
        this.lastFuelAmount = curFuelAmount;
        this.lastOxygenAmount = curOxygenAmount;
        this.lastTankCapacity = curTankCapacity;
        this.lastProgress = curProgress;
        this.lastCycleTicks = curCycleTicks;
        this.lastGenerationFe = curGenerationFe;
        this.lastMembraneLocked = curMembraneLocked;
        this.lastStatus = curStatus;
        this.syncedOnce = true;

        MekMG.NETWORK.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                new PacketSyncFuelCellData(this.containerId, curEnergy, curEnergyCapacity, curFuelGasId,
                        curFuelAmount, curOxygenAmount, curTankCapacity, curProgress, curCycleTicks,
                        curGenerationFe, curMembraneLocked, curStatus));
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        if (index == 0 && isMembraneLocked()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            result = slot.getItem().copy();
            ItemStack stack = result.copy();
            if (index == 0) {
                if (!this.moveItemStackTo(stack, 1, 37, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (isMembraneLocked() || !blockEntity.isMembrane(stack)
                    || !this.moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack);
            slot.onTake(player, stack);
        }
        return result;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        if (blockEntity.isRemoved()) {
            return false;
        }
        Level level = blockEntity.getLevel();
        if (level == null) {
            return false;
        }
        BlockPos pos = blockEntity.getBlockPos();
        if (level.getBlockEntity(pos) != blockEntity) {
            return false;
        }
        if (!level.getBlockState(pos).is(MekMGMachines.FUEL_CELL_GENERATOR.get())) {
            return false;
        }
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0D;
    }
}
