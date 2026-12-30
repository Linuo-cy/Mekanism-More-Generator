package mekmg.machine;

import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.ChemicalTankBuilder;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.gas.IGasHandler;
import mekanism.api.chemical.gas.IGasTank;
import mekanism.api.chemical.gas.attribute.GasAttributes;
import mekanism.api.energy.IEnergyConversionHelper;
import mekanism.api.math.FloatingLong;
import mekmg.Config;
import mekmg.MekMG;
import mekmg.MekMGTags;
import mekmg.network.PacketSyncFuelCellSideConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.IForgeRegistry;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;

/**
 * Fuel Cell Generator:
 * - 1 membrane item slot (tag-based, manual only, locked while cycle active/paused)
 * - 2 chemical (gas) tanks of 16,000 mB each: oxygen (mekanism:oxygen) and combustible fuel (#mek:combustible_chemicals)
 * - Cycle duration: 5s (100 ticks), consumes 1 membrane durability on cycle start,
 *   consumes 1 mB fuel + 2 mB oxygen per tick, produces min(b, 15000) * 25 * C FE/t.
 * - Automatically pauses when energy buffer is full or reactants are insufficient.
 */
public class FuelCellGeneratorBlockEntity extends BlockEntity implements MenuProvider {

    public static final Capability<IGasHandler> GAS_HANDLER_CAPABILITY =
            CapabilityManager.get(new CapabilityToken<>() {});

    private static final ResourceLocation OXYGEN_ID = ResourceLocation.fromNamespaceAndPath("mekanism", "oxygen");
    private static final String TAG_SIDE_CONFIG = "SideConfig";
    private static final int SIDE_CONFIG_LEN = RelativeSide.values().length * CapabilityType.values().length;

    public final OsmoticGeneratorBlockEntity.OsmoticEnergyStorage energy;
    public final IGasTank fuelTank;
    public final IGasTank oxygenTank;
    public final ItemStackHandler itemHandler;

    public int progress;
    private boolean cycleActive;
    public final RunControl control = new RunControl(this, this::isCycleActive);
    // Snapshot of the installed membrane's coefficient C taken at cycle start before durability wear.
    private double cycleMembraneMultiplier;
    private boolean portFlagsApplied;

    private final int[][] sideConfig = new int[RelativeSide.values().length][CapabilityType.values().length];

    private final IEnergyStorage readOnlyEnergy = new ReadOnlyEnergyHandler();
    private final IGasHandler gasInputHandler = new GasInputHandler();
    private final IGasHandler readOnlyGasHandler = new ReadOnlyGasHandler();
    private final IItemHandler readOnlyItemHandler = new ReadOnlyItemHandler();

    private LazyOptional<IEnergyStorage> nullEnergyOptional = LazyOptional.of(() -> readOnlyEnergy);
    private LazyOptional<IGasHandler> nullGasOptional = LazyOptional.of(() -> readOnlyGasHandler);
    private LazyOptional<IItemHandler> nullItemOptional = LazyOptional.of(() -> readOnlyItemHandler);

    private final EnumMap<Direction, LazyOptional<IEnergyStorage>> sidedEnergyCaps = new EnumMap<>(Direction.class);
    private final EnumMap<Direction, LazyOptional<IGasHandler>> sidedGasCaps = new EnumMap<>(Direction.class);

    public FuelCellGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(MekMGMachines.FUEL_CELL_GENERATOR_BE.get(), pos, state);
        int energyCap = Math.max(1, Config.fuelCellEnergyCapacity);
        int maxTransfer = Math.max(energyCap / 4, getMaxEnergyOutputPerTick());
        this.energy = new OsmoticGeneratorBlockEntity.OsmoticEnergyStorage(energyCap, maxTransfer, this::setChanged);

        long tankCap = Math.max(1L, Config.fuelCellTankCapacity);
        this.fuelTank = ChemicalTankBuilder.GAS.input(tankCap, FuelCellGeneratorBlockEntity::isValidFuelGas, this::setChanged);
        this.oxygenTank = ChemicalTankBuilder.GAS.input(tankCap, FuelCellGeneratorBlockEntity::isOxygenGas, this::setChanged);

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
    public static Gas getOxygenGas() {
        IForgeRegistry<Gas> registry = MekanismAPI.gasRegistry();
        if (registry == null) {
            return null;
        }
        Gas oxygen = registry.getValue(OXYGEN_ID);
        return oxygen == null || oxygen.isEmptyType() ? null : oxygen;
    }

    public static boolean isOxygenGas(Gas gas) {
        if (gas == null || gas.isEmptyType()) {
            return false;
        }
        Gas oxygen = getOxygenGas();
        return oxygen != null && gas == oxygen;
    }

    public static boolean isValidFuelGas(Gas gas) {
        return gas != null && !gas.isEmptyType() && gas.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS);
    }

    /**
     * Computes the fuel's total Gas-Burning Generator heat value b (in FE per mB, accounting for burnTicks):
     * {@code feConversion(fuel.getEnergyPerTick() * fuel.getBurnTicks())}.
     */
    public static double getFuelHeatFe(@Nullable Gas gas) {
        if (!isValidFuelGas(gas)) {
            return 0.0D;
        }
        GasAttributes.Fuel fuel = gas.get(GasAttributes.Fuel.class);
        if (fuel == null) {
            return 0.0D;
        }
        int burnTicks = fuel.getBurnTicks();
        if (burnTicks <= 0) {
            return 0.0D;
        }
        FloatingLong energyPerTickJ = fuel.getEnergyPerTick();
        if (energyPerTickJ.isZero()) {
            return 0.0D;
        }
        FloatingLong energyDensityJ = energyPerTickJ.multiply(burnTicks);
        return IEnergyConversionHelper.INSTANCE.feConversion().convertTo(energyDensityJ).doubleValue();
    }

    /**
     * Computes Pa = min(b, 15000) * 25 * C (in FE/t) for the given gas and membrane coefficient C.
     */
    public static int computePowerPerTick(@Nullable Gas gas, double membraneMultiplier) {
        if (membraneMultiplier <= 0.0D) {
            return 0;
        }
        double heatFe = getFuelHeatFe(gas);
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

    public GasStack getFuelStack() {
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

    /** True while a 5-second cycle is running or paused mid-cycle; locks the membrane slot until completion or break. */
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
        invalidateSideCaps(worldSide);
        if (level != null && !level.isClientSide) {
            updatePortFlags();
            OsmoticGeneratorBlock.notifyNeighborOfChange(level, worldPosition, worldSide);
            syncSideConfigToNearby();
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
                    MekMG.NETWORK.send(PacketDistributor.PLAYER.with(() -> player),
                            new PacketSyncFuelCellSideConfig(worldPosition, config));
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
        invalidateAllSidedCaps();
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction oldFacing = getFacing();
        super.setBlockState(state);
        if (oldFacing != getFacing()) {
            invalidateAllSidedCaps();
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
        int rawPower = computePowerPerTick(fuelTank.getType(), mult);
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

    /** Current generation rate in FE/t while actively generating, or 0 when idle/paused. */
    public int getCurrentGenerationFe() {
        if (control.paused()) return 0;
        double mult = cycleMembraneMultiplier > 0.0D ? cycleMembraneMultiplier : getInstalledMembraneMultiplier();
        if (mult <= 0.0D) {
            return 0;
        }
        if (fuelTank.getStored() < Config.fuelCellFuelPerTick || oxygenTank.getStored() < Config.fuelCellOxygenPerTick) {
            return 0;
        }
        int rawPower = computePowerPerTick(fuelTank.getType(), mult);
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
        BlockEntity neighbor = level.getBlockEntity(targetPos);
        if (neighbor == null) {
            return 0;
        }
        IEnergyStorage storage = neighbor.getCapability(ForgeCapabilities.ENERGY, receiveSide).orElse(null);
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

    @NotNull
    private <T> LazyOptional<T> getNullSideCapability(@NotNull Capability<T> cap) {
        if (cap == ForgeCapabilities.ENERGY) {
            return nullEnergyOptional.cast();
        }
        if (cap == GAS_HANDLER_CAPABILITY) {
            return nullGasOptional.cast();
        }
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return nullItemOptional.cast();
        }
        return LazyOptional.empty();
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (side == null) {
            LazyOptional<T> nullCap = getNullSideCapability(cap);
            return nullCap.isPresent() ? nullCap : super.getCapability(cap, null);
        }
        if (cap == ForgeCapabilities.ENERGY) {
            if (getSideMode(side, CapabilityType.ENERGY) == SideMode.OUTPUT) {
                return sidedEnergyCaps.computeIfAbsent(side, d -> LazyOptional.of(() -> energy)).cast();
            }
        } else if (cap == GAS_HANDLER_CAPABILITY) {
            if (getSideMode(side, CapabilityType.GAS) == SideMode.INPUT) {
                return sidedGasCaps.computeIfAbsent(side, d -> LazyOptional.of(() -> gasInputHandler)).cast();
            }
        }
        // Intentionally do NOT expose ForgeCapabilities.ITEM_HANDLER on external sides (membrane slot is manual-only).
        return super.getCapability(cap, side);
    }

    private static void invalidateOptional(@Nullable LazyOptional<?> optional) {
        if (optional != null) {
            optional.invalidate();
        }
    }

    private void invalidateSideCaps(Direction side) {
        invalidateOptional(sidedEnergyCaps.remove(side));
        invalidateOptional(sidedGasCaps.remove(side));
    }

    private void invalidateAllSidedCaps() {
        sidedEnergyCaps.values().forEach(LazyOptional::invalidate);
        sidedEnergyCaps.clear();
        sidedGasCaps.values().forEach(LazyOptional::invalidate);
        sidedGasCaps.clear();
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        invalidateAllSidedCaps();
        nullEnergyOptional.invalidate();
        nullGasOptional.invalidate();
        nullItemOptional.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        nullEnergyOptional = LazyOptional.of(() -> readOnlyEnergy);
        nullGasOptional = LazyOptional.of(() -> readOnlyGasHandler);
        nullItemOptional = LazyOptional.of(() -> readOnlyItemHandler);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putInt("Progress", progress);
        tag.putBoolean("CycleActive", cycleActive);
        control.save(tag);
        tag.putDouble("CycleMembraneMult", cycleMembraneMultiplier);
        tag.put("FuelTank", fuelTank.serializeNBT());
        tag.put("OxygenTank", oxygenTank.serializeNBT());
        tag.put("Items", itemHandler.serializeNBT());
        tag.putIntArray(TAG_SIDE_CONFIG, flattenSideConfig());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy.setEnergySilently(tag.getInt("Energy"));
        cycleActive = tag.getBoolean("CycleActive");
        control.load(tag);
        cycleMembraneMultiplier = cycleActive ? Math.max(0.0D, tag.getDouble("CycleMembraneMult")) : 0.0D;
        progress = cycleActive ? Math.max(0, tag.getInt("Progress")) : 0;
        if (tag.contains("FuelTank")) {
            fuelTank.deserializeNBT(tag.getCompound("FuelTank"));
        } else {
            fuelTank.setEmpty();
        }
        if (tag.contains("OxygenTank")) {
            oxygenTank.deserializeNBT(tag.getCompound("OxygenTank"));
        } else {
            oxygenTank.setEmpty();
        }
        itemHandler.deserializeNBT(tag.getCompound("Items"));
        if (tag.contains(TAG_SIDE_CONFIG)) {
            loadSideConfig(tag.getIntArray(TAG_SIDE_CONFIG));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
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

    private class GasInputHandler implements IGasHandler {

        private IGasTank tankAt(int index) {
            return index == 0 ? fuelTank : oxygenTank;
        }

        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public @NotNull GasStack getChemicalInTank(int tank) {
            if (tank < 0 || tank >= 2) {
                return GasStack.EMPTY;
            }
            return tankAt(tank).getStack();
        }

        @Override
        public void setChemicalInTank(int tank, @NotNull GasStack stack) {
            if (tank >= 0 && tank < 2) {
                tankAt(tank).setStack(stack);
            }
        }

        @Override
        public long getTankCapacity(int tank) {
            if (tank < 0 || tank >= 2) {
                return 0L;
            }
            return tankAt(tank).getCapacity();
        }

        @Override
        public boolean isValid(int tank, @NotNull GasStack stack) {
            if (tank < 0 || tank >= 2) {
                return false;
            }
            return tankAt(tank).isValid(stack);
        }

        @Override
        public @NotNull GasStack insertChemical(int tank, @NotNull GasStack stack, @NotNull Action action) {
            if (stack.isEmpty() || tank < 0 || tank >= 2) {
                return stack;
            }
            return tankAt(tank).insert(stack, action, AutomationType.EXTERNAL);
        }

        @Override
        public @NotNull GasStack extractChemical(int tank, long amount, @NotNull Action action) {
            return GasStack.EMPTY;
        }
    }

    private class ReadOnlyGasHandler implements IGasHandler {

        private IGasTank tankAt(int index) {
            return index == 0 ? fuelTank : oxygenTank;
        }

        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public @NotNull GasStack getChemicalInTank(int tank) {
            if (tank < 0 || tank >= 2) {
                return GasStack.EMPTY;
            }
            return tankAt(tank).getStack();
        }

        @Override
        public void setChemicalInTank(int tank, @NotNull GasStack stack) {
        }

        @Override
        public long getTankCapacity(int tank) {
            if (tank < 0 || tank >= 2) {
                return 0L;
            }
            return tankAt(tank).getCapacity();
        }

        @Override
        public boolean isValid(int tank, @NotNull GasStack stack) {
            if (tank < 0 || tank >= 2) {
                return false;
            }
            return tankAt(tank).isValid(stack);
        }

        @Override
        public @NotNull GasStack insertChemical(int tank, @NotNull GasStack stack, @NotNull Action action) {
            return stack;
        }

        @Override
        public @NotNull GasStack extractChemical(int tank, long amount, @NotNull Action action) {
            return GasStack.EMPTY;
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
