package mekmg.machine;

import mekmg.MekMG;
import mekmg.network.PacketSyncMachineData;
import mekmg.network.PacketSyncSideConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class OsmoticGeneratorMenu extends AbstractContainerMenu {

    public final OsmoticGeneratorBlockEntity blockEntity;
    private final @Nullable ServerPlayer serverPlayer;

    private int energy;
    private int energyCapacity;
    private int brine;
    private int water;
    private int tankCapacity;
    private int progress;
    private int cycleTicks;
    private int generationFe;
    private boolean membraneLocked;

    private int lastEnergy;
    private int lastEnergyCapacity;
    private int lastBrine;
    private int lastWater;
    private int lastTankCapacity;
    private int lastProgress;
    private int lastCycleTicks;
    private int lastGenerationFe;
    private boolean lastMembraneLocked;
    private boolean syncedOnce;

    public OsmoticGeneratorMenu(int id, Inventory inv, OsmoticGeneratorBlockEntity blockEntity) {
        super(MekMGMachines.OSMOTIC_GENERATOR_MENU.get(), id);
        this.blockEntity = blockEntity;
        this.serverPlayer = inv.player instanceof ServerPlayer sp ? sp : null;

        this.energy = blockEntity.getEnergyStored();
        this.energyCapacity = blockEntity.getEnergyCapacity();
        this.brine = blockEntity.getBrineAmount();
        this.water = blockEntity.getWaterAmount();
        this.tankCapacity = blockEntity.getTankCapacity();
        this.progress = blockEntity.getProgress();
        this.cycleTicks = blockEntity.getCycleTicks();
        this.generationFe = blockEntity.getCurrentGenerationFe();
        this.membraneLocked = blockEntity.isMembraneLocked();

        if (blockEntity.tier == OsmoticGeneratorTier.LARGE) {
            // Slots 0..3: 4 membrane slots in a 2x2 grid (max stack 1 each, locked while active/paused)
            addMembraneSlot(0, 46, 34);
            addMembraneSlot(1, 64, 34);
            addMembraneSlot(2, 46, 52);
            addMembraneSlot(3, 64, 52);
            // Slot 4: salt output slot (extraction only)
            addSaltOutputSlot(4, 92, 52);
        } else {
            // Slot 0: membrane slot (max stack 1, locked while active/paused)
            addMembraneSlot(0, 47, 53);
            // Slot 1: salt output slot (extraction only)
            addSaltOutputSlot(1, 100, 53);
        }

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

    public OsmoticGeneratorMenu(int id, Inventory inv, FriendlyByteBuf extraData) {
        this(id, inv, getBlockEntity(inv, extraData));
    }

    private void addMembraneSlot(int index, int x, int y) {
        addSlot(new SlotItemHandler(blockEntity.itemHandler, index, x, y) {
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
    }

    private void addSaltOutputSlot(int index, int x, int y) {
        addSlot(new SlotItemHandler(blockEntity.itemHandler, index, x, y) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return false;
            }
        });
    }

    private static OsmoticGeneratorBlockEntity getBlockEntity(Inventory inv, FriendlyByteBuf extraData) {
        BlockPos pos = extraData.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof OsmoticGeneratorBlockEntity generator) {
            return generator;
        }
        throw new IllegalStateException("Expected OsmoticGeneratorBlockEntity at " + pos + ", found: " + be);
    }

    public int getEnergy() {
        return energy;
    }

    public int getEnergyCapacity() {
        return energyCapacity;
    }

    public int getBrineAmount() {
        return brine;
    }

    public int getWaterAmount() {
        return water;
    }

    public int getTankCapacity() {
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
        Level level = blockEntity.getLevel();
        if (level != null && !level.isClientSide) {
            return blockEntity.isMembraneLocked();
        }
        return membraneLocked;
    }

    public void applySyncedData(int energy, int energyCapacity, int brine, int water,
                                int tankCapacity, int progress, int cycleTicks, int generationFe,
                                boolean membraneLocked) {
        this.energy = energy;
        this.energyCapacity = energyCapacity;
        this.brine = brine;
        this.water = water;
        this.tankCapacity = tankCapacity;
        this.progress = progress;
        this.cycleTicks = cycleTicks;
        this.generationFe = generationFe;
        this.membraneLocked = membraneLocked;
    }

    @Override
    public void sendAllDataToRemote() {
        super.sendAllDataToRemote();
        if (serverPlayer != null) {
            sendMachineDataToClient();
            if (blockEntity.tier == OsmoticGeneratorTier.NORMAL) {
                MekMG.NETWORK.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                        new PacketSyncSideConfig(blockEntity.getBlockPos(), blockEntity.flattenSideConfig()));
            }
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
        int curBrine = blockEntity.getBrineAmount();
        int curWater = blockEntity.getWaterAmount();
        int curTankCapacity = blockEntity.getTankCapacity();
        int curProgress = blockEntity.getProgress();
        int curCycleTicks = blockEntity.getCycleTicks();
        int curGenerationFe = blockEntity.getCurrentGenerationFe();
        boolean curMembraneLocked = blockEntity.isMembraneLocked();

        if (!syncedOnce
                || curEnergy != lastEnergy
                || curEnergyCapacity != lastEnergyCapacity
                || curBrine != lastBrine
                || curWater != lastWater
                || curTankCapacity != lastTankCapacity
                || curProgress != lastProgress
                || curCycleTicks != lastCycleTicks
                || curGenerationFe != lastGenerationFe
                || curMembraneLocked != lastMembraneLocked) {
            sendMachineDataToClient(curEnergy, curEnergyCapacity, curBrine, curWater,
                    curTankCapacity, curProgress, curCycleTicks, curGenerationFe, curMembraneLocked);
        }
    }

    private void sendMachineDataToClient() {
        sendMachineDataToClient(
                blockEntity.getEnergyStored(),
                blockEntity.getEnergyCapacity(),
                blockEntity.getBrineAmount(),
                blockEntity.getWaterAmount(),
                blockEntity.getTankCapacity(),
                blockEntity.getProgress(),
                blockEntity.getCycleTicks(),
                blockEntity.getCurrentGenerationFe(),
                blockEntity.isMembraneLocked()
        );
    }

    private void sendMachineDataToClient(int curEnergy, int curEnergyCapacity, int curBrine, int curWater,
                                         int curTankCapacity, int curProgress, int curCycleTicks, int curGenerationFe,
                                         boolean curMembraneLocked) {
        if (serverPlayer == null) {
            return;
        }
        this.energy = curEnergy;
        this.energyCapacity = curEnergyCapacity;
        this.brine = curBrine;
        this.water = curWater;
        this.tankCapacity = curTankCapacity;
        this.progress = curProgress;
        this.cycleTicks = curCycleTicks;
        this.generationFe = curGenerationFe;
        this.membraneLocked = curMembraneLocked;

        this.lastEnergy = curEnergy;
        this.lastEnergyCapacity = curEnergyCapacity;
        this.lastBrine = curBrine;
        this.lastWater = curWater;
        this.lastTankCapacity = curTankCapacity;
        this.lastProgress = curProgress;
        this.lastCycleTicks = curCycleTicks;
        this.lastGenerationFe = curGenerationFe;
        this.lastMembraneLocked = curMembraneLocked;
        this.syncedOnce = true;

        MekMG.NETWORK.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                new PacketSyncMachineData(this.containerId, curEnergy, curEnergyCapacity, curBrine, curWater,
                        curTankCapacity, curProgress, curCycleTicks, curGenerationFe, curMembraneLocked));
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        int membraneSlots = blockEntity.getMembraneSlotCount();
        int machineSlots = blockEntity.getTotalSlots();
        if (index < membraneSlots && isMembraneLocked()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            result = slot.getItem().copy();
            // Move a copy so partial extractions also go through ItemStackHandler.onContentsChanged.
            ItemStack stack = result.copy();
            if (index < machineSlots) {
                if (!this.moveItemStackTo(stack, machineSlots, machineSlots + 36, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (isMembraneLocked() || !blockEntity.isMembrane(stack)
                    || !this.moveItemStackTo(stack, 0, membraneSlots, false)) {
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
        Block expectedBlock = blockEntity.tier == OsmoticGeneratorTier.LARGE
                ? MekMGMachines.LARGE_OSMOTIC_GENERATOR.get()
                : MekMGMachines.OSMOTIC_GENERATOR.get();
        if (!level.getBlockState(pos).is(expectedBlock)) {
            return false;
        }
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0D;
    }
}
