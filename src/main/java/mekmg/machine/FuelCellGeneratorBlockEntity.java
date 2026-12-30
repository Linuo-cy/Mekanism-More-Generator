package mekmg.machine;

import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.datamaps.IMekanismDataMapTypes;
import mekanism.api.datamaps.chemical.attribute.ChemicalFuel;
import mekanism.api.energy.IEnergyConversionHelper;
import mekmg.Config;
import mekmg.MekMGDataComponents;
import mekmg.MekMGTags;
import mekmg.network.PacketSyncFuelCellSideConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Fuel Cell Generator (1.21.1 NeoForge + Mekanism 10.7):
 * - 1 membrane item slot (tag-based, manual only, locked while cycle active/paused)
 * - 2 chemical tanks of 16,000 mB each: oxygen (mekanism:oxygen) and combustible fuel (#mek:combustible_chemicals)
 * - Cycle duration: 5s (100 ticks), consumes 1 membrane durability on cycle start,
 *   consumes 1 mB fuel + 2 mB oxygen per tick, produces min(b, 15000) * 25 * C FE/t.
 * - Automatically pauses when energy buffer is full or reactants are insufficient.
 */
public class FuelCellGeneratorBlockEntity extends BlockEntity implements MenuProvider {

    public static final BlockCapability<IChemicalHandler, Direction> CHEMICAL_CAP =
            BlockCapability.createSided(ResourceLocation.fromNamespaceAndPath("mekanism", "chemical_handler"), IChemicalHandler.class);

    public static final ResourceKey<Chemical> OXYGEN_KEY =
            ResourceKey.create(MekanismAPI.CHEMICAL_REGISTRY_NAME, ResourceLocation.fromNamespaceAndPath("mekanism", "oxygen"));

    private static final String TAG_SIDE_CONFIG = "SideConfig";
    private static final int SIDE_CONFIG_LEN = RelativeSide.values().length * CapabilityType.values().length;

    public final OsmoticGeneratorBlockEntity.OsmoticEnergyStorage energy;
    public final IChemicalTank fuelTank;
    public final IChemicalTank oxygenTank;
    public final ItemStackHandler itemHandler;

    public int progress;
    private boolean cycleActive;
    public final RunControl control = new RunControl(this, this::isCycleActive);
    private double cycleMembraneMultiplier;
    private boolean portFlagsApplied;

    private final int[][] sideConfig = new int[RelativeSide.values().length][CapabilityType.values().length];

    private final IEnergyStorage readOnlyEnergy = new ReadOnlyEnergyHandler();
    private final IChemicalHandler chemicalInputHandler = new ChemicalInputHandler();
    private final IChemicalHandler readOnlyChemicalHandler = new ReadOnlyChemicalHandler();
    private final IItemHandler readOnlyItemHandler = new ReadOnlyItemHandler();

    public FuelCellGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(MekMGMachines.FUEL_CELL_GENERATOR_BE.get(), pos, state);
        int energyCap = Math.max(1, Config.fuelCellEnergyCapacity);
        int maxTransfer = Math.max(energyCap / 4, getMaxEnergyOutputPerTick());
        this.energy = new OsmoticGeneratorBlockEntity.OsmoticEnergyStorage(energyCap, maxTransfer, this::setChanged);

        long tankCap = Math.max(1L, Config.fuelCellTankCapacity);
        this.fuelTank = BasicChemicalTank.inputModern(tankCap, FuelCellGeneratorBlockEntity::isValidFuelStack, this::setChanged);
        this.oxygenTank = BasicChemicalTank.inputModern(tankCap, FuelCellGeneratorBlockEntity::isOxygenStack, this::setChanged);

        this.itemHandler = new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return slot == 0 && MekMGTags.isMembrane(stack);
            }

            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (slot == 0 && isMembraneLocked()) {
                    return stack;
                }
                return super.insertItem(slot, stack, simulate);
            }

            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot == 0 && isMembraneLocked()) {
                    return ItemStack.EMPTY;
                }
                return super.extractItem(slot, amount, simulate);
            }

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };

        initDefaultSideConfig();
    }

    public enum CapabilityType {
        ENERGY, GAS
    }

    public enum SideMode {
        NONE, INPUT, OUTPUT
    }

    public enum Status {
        RUNNING,
        NO_MEMBRANE,
        NO_FUEL,
        NO_OXYGEN,
        ENERGY_FULL,
        PAUSED
    }

    @Nullable
    public static Chemical getOxygenChemical() {
        return MekanismAPI.CHEMICAL_REGISTRY.getHolder(OXYGEN_KEY).map(Holder::value).orElse(null);
    }

    public static boolean isOxygenStack(ChemicalStack stack) {
        return stack != null && !stack.isEmpty() && stack.getChemicalHolder().is(OXYGEN_KEY);
    }

    public static boolean isValidFuelStack(ChemicalStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS);
    }

    /**
     * Computes the fuel's total Gas-Burning Generator heat value b (in FE per mB, accounting for burnTicks):
     * {@code feConversion(fuel.energyDensity())}.
     */
    public static double getFuelHeatFe(@Nullable Holder<Chemical> holder) {
        if (holder == null || !holder.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS)) {
            return 0.0D;
        }
        ChemicalFuel fuel = holder.getData(IMekanismDataMapTypes.INSTANCE.chemicalFuel());
        if (fuel == null) {
            return 0.0D;
        }
        long energyDensityJ = fuel.energyDensity();
        if (energyDensityJ <= 0L) {
            return 0.0D;
        }
        return IEnergyConversionHelper.INSTANCE.feConversion().convertToDouble(energyDensityJ);
    }

    /**
     * Computes Pa = min(b, 15000) * 25 * C (in FE/t) for the given chemical holder and membrane coefficient C.
     */
    public static int computePowerPerTick(@Nullable Holder<Chemical> holder, double membraneMultiplier) {
        if (membraneMultiplier <= 0.0D) {
            return 0;
        }
        double heatFe = getFuelHeatFe(holder);
        if (heatFe <= 0.0D) {
            return 0;
        }
        double cappedHeat = Math.min(heatFe, Config.fuelCellMaxFuelHeat);
        double rawPower = cappedHeat * Config.fuelCellPowerMultiplier * membraneMultiplier;
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, Math.round(rawPower)));
    }

    public boolean isMembrane(ItemStack stack) {
        return MekMGTags.isMembrane(stack);
    }

    private double getInstalledMembraneMultiplier() {
        ItemStack stack = itemHandler.getStackInSlot(0);
        if (MekMGTags.isAdvancedMembrane(stack)) {
            return Config.fuelCellAdvancedMembraneMultiplier;
        }
        if (MekMGTags.isMembrane(stack)) {
            return Config.fuelCellNormalMembraneMultiplier;
        }
        return 0.0D;
    }

    public Direction getFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(FuelCellGeneratorBlock.FACING)
                ? state.getValue(FuelCellGeneratorBlock.FACING)
                : Direction.NORTH;
    }

    public int getEnergyStored() {
        return energy.getEnergyStored();
    }

    public int getEnergyCapacity() {
        return energy.getMaxEnergyStored();
    }

    public ChemicalStack getFuelStack() {
        return fuelTank.getStack();
    }

    public long getFuelAmount() {
        return fuelTank.getStored();
    }

    public long getOxygenAmount() {
        return oxygenTank.getStored();
    }

    public long getTankCapacity() {
        return fuelTank.getCapacity();
    }

    public int getProgress() {
        return progress;
    }

    public int getCycleTicks() {
        return Math.max(1, Config.fuelCellCycleTicks);
    }

    public boolean isCycleActive() {
        return cycleActive;
    }

    public boolean isMembraneLocked() {
        return cycleActive || progress > 0;
    }

    private void initDefaultSideConfig() {
        sideConfig[RelativeSide.BACK.ordinal()][CapabilityType.ENERGY.ordinal()] = SideMode.OUTPUT.ordinal();
        sideConfig[RelativeSide.LEFT.ordinal()][CapabilityType.GAS.ordinal()] = SideMode.INPUT.ordinal();
        sideConfig[RelativeSide.RIGHT.ordinal()][CapabilityType.GAS.ordinal()] = SideMode.INPUT.ordinal();
    }

    private static SideMode sanitizeMode(CapabilityType type, SideMode mode) {
        if (type == CapabilityType.ENERGY && mode == SideMode.INPUT) {
            return SideMode.NONE;
        }
        if (type == CapabilityType.GAS && mode == SideMode.OUTPUT) {
            return SideMode.NONE;
        }
        return mode;
    }

    public SideMode getSideMode(RelativeSide side, CapabilityType type) {
        return SideMode.values()[sideConfig[side.ordinal()][type.ordinal()]];
    }

    public SideMode getSideMode(Direction worldSide, CapabilityType type) {
        return getSideMode(RelativeSide.fromDirections(getFacing(), worldSide), type);
    }

    public void setSideMode(RelativeSide side, CapabilityType type, SideMode mode) {
        SideMode sanitized = sanitizeMode(type, mode);
        int sIdx = side.ordinal();
        int tIdx = type.ordinal();
        if (sideConfig[sIdx][tIdx] == sanitized.ordinal()) {
            return;
        }
        sideConfig[sIdx][tIdx] = sanitized.ordinal();
        setChanged();
        Direction worldSide = side.getDirection(getFacing());
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
            if (!level.isClientSide) {
                updatePortFlags();
                OsmoticGeneratorBlock.notifyNeighborOfChange(level, worldPosition, worldSide);
                syncSideConfigToNearby();
            }
        }
    }

    public void setSideMode(Direction worldSide, CapabilityType type, SideMode mode) {
        setSideMode(RelativeSide.fromDirections(getFacing(), worldSide), type, mode);
    }

    private void syncSideConfigToNearby() {
        if (level instanceof ServerLevel serverLevel) {
            int[] config = flattenSideConfig();
            for (ServerPlayer player : serverLevel.players()) {
                if (player.distanceToSqr(Vec3.atCenterOf(worldPosition)) < 4096.0D) {
                    PacketDistributor.sendToPlayer(player, new PacketSyncFuelCellSideConfig(worldPosition, config));
                }
            }
        }
    }

    public int[] flattenSideConfig() {
        int[] out = new int[SIDE_CONFIG_LEN];
        int i = 0;
        for (int[] row : sideConfig) {
            for (int mode : row) {
                out[i++] = mode;
            }
        }
        return out;
    }

    public void loadSideConfig(int[] data) {
        if (data == null) {
            return;
        }
        SideMode[] modes = SideMode.values();
        CapabilityType[] types = CapabilityType.values();
        for (int i = 0; i < data.length && i < SIDE_CONFIG_LEN; i++) {
            int sIdx = i / types.length;
            int tIdx = i % types.length;
            int clamped = Math.max(0, Math.min(modes.length - 1, data[i]));
            sideConfig[sIdx][tIdx] = sanitizeMode(types[tIdx], modes[clamped]).ordinal();
        }
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
        }
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction oldFacing = getFacing();
        super.setBlockState(state);
        if (oldFacing != getFacing()) {
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
            }
            portFlagsApplied = false;
        }
    }

    private void updatePortFlags() {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState state = getBlockState();
        BlockState updated = state
                .setValue(FuelCellGeneratorBlock.PORT_NORTH, hasAnyMode(Direction.NORTH))
                .setValue(FuelCellGeneratorBlock.PORT_SOUTH, hasAnyMode(Direction.SOUTH))
                .setValue(FuelCellGeneratorBlock.PORT_EAST, hasAnyMode(Direction.EAST))
                .setValue(FuelCellGeneratorBlock.PORT_WEST, hasAnyMode(Direction.WEST))
                .setValue(FuelCellGeneratorBlock.PORT_UP, hasAnyMode(Direction.UP))
                .setValue(FuelCellGeneratorBlock.PORT_DOWN, hasAnyMode(Direction.DOWN));
        if (!updated.equals(state)) {
            level.setBlock(worldPosition, updated, Block.UPDATE_ALL);
        }
    }

    private boolean hasAnyMode(Direction side) {
        return getSideMode(side, CapabilityType.ENERGY) != SideMode.NONE
                || getSideMode(side, CapabilityType.GAS) != SideMode.NONE;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FuelCellGeneratorBlockEntity be) {
        be.tickServer();
    }

    private void tickServer() {
        if (!portFlagsApplied) {
            updatePortFlags();
            portFlagsApplied = true;
        }

        int powerPerTick = getCurrentGenerationFe();
        if (powerPerTick > 0) {
            if (!cycleActive) {
                cycleActive = true;
                progress = 0;
            }
            if (cycleMembraneMultiplier <= 0.0D) {
                cycleMembraneMultiplier = getInstalledMembraneMultiplier();
                damageInstalledMembrane();
            }

            fuelTank.shrinkStack(Config.fuelCellFuelPerTick, Action.EXECUTE);
            oxygenTank.shrinkStack(Config.fuelCellOxygenPerTick, Action.EXECUTE);
            energy.setEnergy(energy.getEnergyStored() + powerPerTick);

            if (++progress >= getCycleTicks()) {
                progress = 0;
                cycleActive = false;
                control.cycleFinished();
                cycleMembraneMultiplier = 0.0D;
            }
            setChanged();
        }

        ejectEnergy();
    }

    private void damageInstalledMembrane() {
        ItemStack stack = itemHandler.getStackInSlot(0);
        if (MekMGTags.isMembrane(stack) && stack.isDamageableItem()) {
            int nextDamage = stack.getDamageValue() + 1;
            if (nextDamage >= stack.getMaxDamage()) {
                itemHandler.setStackInSlot(0, ItemStack.EMPTY);
            } else {
                ItemStack updated = stack.copy();
                updated.setDamageValue(nextDamage);
                itemHandler.setStackInSlot(0, updated);
            }
        }
    }

    public Status getStatus() {
        if (control.paused()) return Status.PAUSED;
        double mult = cycleMembraneMultiplier > 0.0D ? cycleMembraneMultiplier : getInstalledMembraneMultiplier();
        if (mult <= 0.0D) {
            return Status.NO_MEMBRANE;
        }
        if (fuelTank.getStored() < Config.fuelCellFuelPerTick) {
            return Status.NO_FUEL;
        }
        int rawPower = computePowerPerTick(fuelTank.getTypeHolder(), mult);
        if (rawPower <= 0) {
            return Status.NO_FUEL;
        }
        if (oxygenTank.getStored() < Config.fuelCellOxygenPerTick) {
            return Status.NO_OXYGEN;
        }
        int powerPerTick = Math.min(rawPower, energy.getMaxEnergyStored());
        if ((long) energy.getEnergyStored() + powerPerTick > energy.getMaxEnergyStored()) {
            return Status.ENERGY_FULL;
        }
        return Status.RUNNING;
    }

    public int getCurrentGenerationFe() {
        if (control.paused()) return 0;
        double mult = cycleMembraneMultiplier > 0.0D ? cycleMembraneMultiplier : getInstalledMembraneMultiplier();
        if (mult <= 0.0D) {
            return 0;
        }
        if (fuelTank.getStored() < Config.fuelCellFuelPerTick || oxygenTank.getStored() < Config.fuelCellOxygenPerTick) {
            return 0;
        }
        int rawPower = computePowerPerTick(fuelTank.getTypeHolder(), mult);
        if (rawPower <= 0) {
            return 0;
        }
        int powerPerTick = Math.min(rawPower, energy.getMaxEnergyStored());
        return (long) energy.getEnergyStored() + powerPerTick <= energy.getMaxEnergyStored() ? powerPerTick : 0;
    }

    private int getMaxEnergyOutputPerTick() {
        double maxC = Math.max(Config.fuelCellNormalMembraneMultiplier, Config.fuelCellAdvancedMembraneMultiplier);
        long maxGen = Math.round((double) Config.fuelCellMaxFuelHeat * Config.fuelCellPowerMultiplier * maxC);
        return (int) Math.min(Math.max(1L, maxGen * 2L), Integer.MAX_VALUE);
    }

    private void ejectEnergy() {
        if (level == null || level.isClientSide || energy.getEnergyStored() <= 0) {
            return;
        }
        int maxOutput = Math.min(energy.getEnergyStored(), getMaxEnergyOutputPerTick());
        if (maxOutput <= 0) {
            return;
        }
        int remaining = maxOutput;
        for (Direction side : Direction.values()) {
            if (remaining <= 0) {
                break;
            }
            if (getSideMode(side, CapabilityType.ENERGY) == SideMode.OUTPUT) {
                remaining -= pushEnergyTo(worldPosition.relative(side), side.getOpposite(), remaining);
            }
        }
    }

    private int pushEnergyTo(BlockPos targetPos, Direction receiveSide, int maxOffer) {
        if (level == null || maxOffer <= 0 || !level.isLoaded(targetPos)) {
            return 0;
        }
        IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, targetPos, receiveSide);
        if (storage == null || !storage.canReceive()) {
            return 0;
        }
        int accepted = storage.receiveEnergy(maxOffer, false);
        if (accepted > 0) {
            energy.extractEnergy(accepted, false);
        }
        return accepted;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.mekmg.fuel_cell_generator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new FuelCellGeneratorMenu(id, playerInventory, this);
    }

    @Nullable
    public IEnergyStorage getEnergyCapability(@Nullable Direction side) {
        if (side == null) {
            return readOnlyEnergy;
        }
        return getSideMode(side, CapabilityType.ENERGY) == SideMode.OUTPUT ? energy : null;
    }

    @Nullable
    public IChemicalHandler getChemicalCapability(@Nullable Direction side) {
        if (side == null) {
            return readOnlyChemicalHandler;
        }
        return getSideMode(side, CapabilityType.GAS) == SideMode.INPUT ? chemicalInputHandler : null;
    }

    @Nullable
    public IItemHandler getItemCapability(@Nullable Direction side) {
        // Manual-only membrane slot: only null-side read-only capability for WTHIT/Jade inspection.
        return side == null ? readOnlyItemHandler : null;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (energy.getEnergyStored() > 0) {
            components.set(MekMGDataComponents.STORED_ENERGY.get(), energy.getEnergyStored());
        }
        if (!fuelTank.isEmpty()) {
            components.set(MekMGDataComponents.FUEL_TANK.get(), fuelTank.getStack().copy());
        }
        if (!oxygenTank.isEmpty()) {
            components.set(MekMGDataComponents.OXYGEN_TANK.get(), oxygenTank.getStack().copy());
        }
        ItemStack membrane = itemHandler.getStackInSlot(0);
        if (!membrane.isEmpty()) {
            NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
            items.set(0, membrane.copy());
            components.set(MekMGDataComponents.MACHINE_ITEMS.get(), ItemContainerContents.fromItems(items));
        }
        int[] flat = flattenSideConfig();
        List<Integer> list = new ArrayList<>(flat.length);
        for (int v : flat) {
            list.add(v);
        }
        components.set(MekMGDataComponents.SIDE_CONFIG.get(), list);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        Integer stored = input.get(MekMGDataComponents.STORED_ENERGY.get());
        if (stored != null) {
            energy.setEnergySilently(stored);
        }
        ChemicalStack fuel = input.get(MekMGDataComponents.FUEL_TANK.get());
        if (fuel != null && !fuel.isEmpty()) {
            fuelTank.setStack(fuel.copy());
        }
        ChemicalStack oxygen = input.get(MekMGDataComponents.OXYGEN_TANK.get());
        if (oxygen != null && !oxygen.isEmpty()) {
            oxygenTank.setStack(oxygen.copy());
        }
        ItemContainerContents items = input.get(MekMGDataComponents.MACHINE_ITEMS.get());
        if (items != null) {
            NonNullList<ItemStack> list = NonNullList.withSize(1, ItemStack.EMPTY);
            items.copyInto(list);
            itemHandler.setStackInSlot(0, list.get(0));
        }
        List<Integer> cfg = input.get(MekMGDataComponents.SIDE_CONFIG.get());
        if (cfg != null) {
            int[] arr = new int[Math.min(SIDE_CONFIG_LEN, cfg.size())];
            for (int i = 0; i < arr.length; i++) {
                arr[i] = cfg.get(i);
            }
            loadSideConfig(arr);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putInt("Progress", progress);
        tag.putBoolean("CycleActive", cycleActive);
        control.save(tag);
        tag.putDouble("CycleMembraneMult", cycleMembraneMultiplier);
        tag.put("FuelTank", fuelTank.serializeNBT(registries));
        tag.put("OxygenTank", oxygenTank.serializeNBT(registries));
        tag.put("Items", itemHandler.serializeNBT(registries));
        tag.putIntArray(TAG_SIDE_CONFIG, flattenSideConfig());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.setEnergySilently(tag.getInt("Energy"));
        cycleActive = tag.getBoolean("CycleActive");
        control.load(tag);
        cycleMembraneMultiplier = cycleActive ? Math.max(0.0D, tag.getDouble("CycleMembraneMult")) : 0.0D;
        progress = cycleActive ? Math.max(0, tag.getInt("Progress")) : 0;
        if (tag.contains("FuelTank")) {
            fuelTank.deserializeNBT(registries, tag.getCompound("FuelTank"));
        } else {
            fuelTank.setEmpty();
        }
        if (tag.contains("OxygenTank")) {
            oxygenTank.deserializeNBT(registries, tag.getCompound("OxygenTank"));
        } else {
            oxygenTank.setEmpty();
        }
        itemHandler.deserializeNBT(registries, tag.getCompound("Items"));
        if (tag.contains(TAG_SIDE_CONFIG)) {
            loadSideConfig(tag.getIntArray(TAG_SIDE_CONFIG));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadAdditional(tag, registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            handleUpdateTag(tag, registries);
        }
    }

    private class ChemicalInputHandler implements IChemicalHandler {

        private IChemicalTank tankAt(int index) {
            return index == 0 ? fuelTank : oxygenTank;
        }

        @Override
        public int getChemicalTanks() {
            return 2;
        }

        @Override
        public @NotNull ChemicalStack getChemicalInTank(int tank) {
            if (tank < 0 || tank >= 2) {
                return ChemicalStack.EMPTY;
            }
            return tankAt(tank).getStack();
        }

        @Override
        public void setChemicalInTank(int tank, @NotNull ChemicalStack stack) {
            if (tank >= 0 && tank < 2) {
                tankAt(tank).setStack(stack);
            }
        }

        @Override
        public long getChemicalTankCapacity(int tank) {
            if (tank < 0 || tank >= 2) {
                return 0L;
            }
            return tankAt(tank).getCapacity();
        }

        @Override
        public boolean isValid(int tank, @NotNull ChemicalStack stack) {
            if (tank < 0 || tank >= 2) {
                return false;
            }
            return tankAt(tank).isValid(stack);
        }

        @Override
        public @NotNull ChemicalStack insertChemical(int tank, @NotNull ChemicalStack stack, @NotNull Action action) {
            if (stack.isEmpty() || tank < 0 || tank >= 2) {
                return stack;
            }
            return tankAt(tank).insert(stack, action, AutomationType.EXTERNAL);
        }

        @Override
        public @NotNull ChemicalStack extractChemical(int tank, long amount, @NotNull Action action) {
            return ChemicalStack.EMPTY;
        }
    }

    private class ReadOnlyChemicalHandler implements IChemicalHandler {

        private IChemicalTank tankAt(int index) {
            return index == 0 ? fuelTank : oxygenTank;
        }

        @Override
        public int getChemicalTanks() {
            return 2;
        }

        @Override
        public @NotNull ChemicalStack getChemicalInTank(int tank) {
            if (tank < 0 || tank >= 2) {
                return ChemicalStack.EMPTY;
            }
            return tankAt(tank).getStack();
        }

        @Override
        public void setChemicalInTank(int tank, @NotNull ChemicalStack stack) {
        }

        @Override
        public long getChemicalTankCapacity(int tank) {
            if (tank < 0 || tank >= 2) {
                return 0L;
            }
            return tankAt(tank).getCapacity();
        }

        @Override
        public boolean isValid(int tank, @NotNull ChemicalStack stack) {
            if (tank < 0 || tank >= 2) {
                return false;
            }
            return tankAt(tank).isValid(stack);
        }

        @Override
        public @NotNull ChemicalStack insertChemical(int tank, @NotNull ChemicalStack stack, @NotNull Action action) {
            return stack;
        }

        @Override
        public @NotNull ChemicalStack extractChemical(int tank, long amount, @NotNull Action action) {
            return ChemicalStack.EMPTY;
        }
    }

    private class ReadOnlyEnergyHandler implements IEnergyStorage {

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return energy.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return energy.getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    }

    private class ReadOnlyItemHandler implements IItemHandler {

        @Override
        public int getSlots() {
            return itemHandler.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return itemHandler.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return itemHandler.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return false;
        }
    }
}
