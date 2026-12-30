package mekmg.machine;

import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekmg.MekMGDataComponents;
import mekmg.MekMGTags;
import mekmg.network.PacketSyncSideConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class OsmoticGeneratorBlockEntity extends BlockEntity implements MenuProvider {

    public static final int BRINE_PER_CYCLE = 100;
    public static final int WATER_PER_CYCLE = 100;
    public static final int SALT_PER_CYCLE = 1;
    private static final String TAG_SIDE_CONFIG = "SideConfig";

    private static final ResourceLocation BRINE_FLUID_ID = ResourceLocation.fromNamespaceAndPath("mekanism", "brine");
    private static final ResourceLocation SALT_ITEM_ID = ResourceLocation.fromNamespaceAndPath("mekanism", "salt");

    public final OsmoticGeneratorTier tier;
    public final OsmoticEnergyStorage energy;
    public final FluidTank brineTank;
    public final FluidTank waterTank;
    public final ItemStackHandler itemHandler;
    public int progress;
    private boolean cycleActive;
    public final RunControl control = new RunControl(this, this::isCycleActive);
    // Snapshot before consuming durability, including the final use of any installed membrane.
    private int cyclePower;

    /** Per-relative-side port configuration for the normal generator: [RelativeSide.ordinal()][CapabilityType.ordinal()] = SideMode.ordinal(). */
    private final int[][] sideConfig = new int[RelativeSide.values().length][CapabilityType.values().length];
    private boolean boundingChecked;
    private int boundingRetryCounter;
    private boolean portFlagsApplied;

    private final IEnergyStorage readOnlyEnergy = new ReadOnlyEnergyHandler();
    private final IFluidHandler brineInputHandler = new FluidPortHandler(true);
    private final IFluidHandler waterOutputHandler = new FluidPortHandler(false);
    private final IFluidHandler readOnlyFluidHandler = new ReadOnlyFluidHandler();
    private final IItemHandler saltOutputHandler = new ItemOutputHandler();
    private final IItemHandler readOnlyItemHandler = new ReadOnlyItemHandler();

    public OsmoticGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(MekMGMachines.OSMOTIC_GENERATOR_BE.get(), pos, state);
        this.tier = state.is(MekMGMachines.LARGE_OSMOTIC_GENERATOR.get())
                ? OsmoticGeneratorTier.LARGE : OsmoticGeneratorTier.NORMAL;
        int energyCap = tier.getEnergyCapacity();
        int maxTransfer = Math.max(energyCap / 4, getMaxEnergyOutputPerTick());
        this.energy = new OsmoticEnergyStorage(energyCap, maxTransfer, this::setChanged);
        this.brineTank = new FluidTank(tier.getTankCapacity(), stack -> {
            Fluid brine = getBrineFluid();
            return brine != null && stack.getFluid() == brine;
        }) {
            @Override
            protected void onContentsChanged() {
                setChanged();
            }
        };
        this.waterTank = new FluidTank(tier.getTankCapacity(), stack -> stack.getFluid() == Fluids.WATER) {
            @Override
            protected void onContentsChanged() {
                setChanged();
            }
        };
        this.itemHandler = new ItemStackHandler(getTotalSlots()) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return isMembraneSlot(slot) && isMembrane(stack);
            }

            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (isMembraneSlot(slot) && isMembraneLocked()) {
                    return stack;
                }
                return super.insertItem(slot, stack, simulate);
            }

            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (isMembraneSlot(slot) && isMembraneLocked()) {
                    return ItemStack.EMPTY;
                }
                return super.extractItem(slot, amount, simulate);
            }

            @Override
            public int getSlotLimit(int slot) {
                return isMembraneSlot(slot) ? 1 : super.getSlotLimit(slot);
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
        initDefaultSideConfig();
    }

    public enum CapabilityType {
        ENERGY, FLUID, ITEM
    }

    public enum SideMode {
        NONE, INPUT, OUTPUT
    }

    @Nullable
    public static Fluid getBrineFluid() {
        return BuiltInRegistries.FLUID.getOptional(BRINE_FLUID_ID).orElse(null);
    }

    @Nullable
    public static Item getSaltItem() {
        return BuiltInRegistries.ITEM.getOptional(SALT_ITEM_ID).orElse(null);
    }

    public boolean isMembrane(ItemStack stack) {
        return MekMGTags.isMembrane(stack);
    }

    /** Number of membrane slots: 1 for normal generator, 4 for large generator. */
    public int getMembraneSlotCount() {
        return tier == OsmoticGeneratorTier.LARGE ? 4 : 1;
    }

    /** Index of the salt output slot (1 for normal, 4 for large). */
    public int getSaltSlotIndex() {
        return getMembraneSlotCount();
    }

    /** Total inventory slot count (membrane slots + 1 salt output slot). */
    public int getTotalSlots() {
        return getMembraneSlotCount() + 1;
    }

    public boolean isMembraneSlot(int slot) {
        return slot >= 0 && slot < getMembraneSlotCount();
    }

    public Direction getFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(OsmoticGeneratorBlock.FACING)
                ? state.getValue(OsmoticGeneratorBlock.FACING)
                : Direction.NORTH;
    }

    public int getEnergyStored() {
        return energy.getEnergyStored();
    }

    public int getEnergyCapacity() {
        return energy.getMaxEnergyStored();
    }

    public int getBrineAmount() {
        return brineTank.getFluidAmount();
    }

    public int getWaterAmount() {
        return waterTank.getFluidAmount();
    }

    public int getTankCapacity() {
        return brineTank.getCapacity();
    }

    public int getProgress() {
        return progress;
    }

    public int getCycleTicks() {
        return tier.getCycleTicks();
    }

    public boolean isCycleActive() {
        return cycleActive;
    }

    /** True while a brine cycle is running or paused mid-cycle; locks the membrane slot until the cycle ends or the machine is broken. */
    public boolean isMembraneLocked() {
        return cycleActive || progress > 0;
    }

    private void initDefaultSideConfig() {
        if (tier == OsmoticGeneratorTier.NORMAL) {
            sideConfig[RelativeSide.BACK.ordinal()][CapabilityType.ENERGY.ordinal()] = SideMode.OUTPUT.ordinal();
            sideConfig[RelativeSide.LEFT.ordinal()][CapabilityType.FLUID.ordinal()] = SideMode.INPUT.ordinal();
            sideConfig[RelativeSide.RIGHT.ordinal()][CapabilityType.FLUID.ordinal()] = SideMode.OUTPUT.ordinal();
            sideConfig[RelativeSide.RIGHT.ordinal()][CapabilityType.ITEM.ordinal()] = SideMode.OUTPUT.ordinal();
        }
    }

    private static SideMode sanitizeMode(CapabilityType type, SideMode mode) {
        if ((type == CapabilityType.ENERGY || type == CapabilityType.ITEM) && mode == SideMode.INPUT) {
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
        if (tier != OsmoticGeneratorTier.NORMAL) {
            return;
        }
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
                    PacketDistributor.sendToPlayer(player, new PacketSyncSideConfig(worldPosition, config));
                }
            }
        }
    }

    public int[] flattenSideConfig() {
        int[] out = new int[18];
        int i = 0;
        for (int[] row : sideConfig) {
            for (int mode : row) {
                out[i++] = mode;
            }
        }
        return out;
    }

    public void loadSideConfig(int[] data) {
        if (tier != OsmoticGeneratorTier.NORMAL || data == null) {
            return;
        }
        SideMode[] modes = SideMode.values();
        CapabilityType[] types = CapabilityType.values();
        for (int i = 0; i < data.length && i < 18; i++) {
            int sIdx = i / 3;
            int tIdx = i % 3;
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
        if (tier == OsmoticGeneratorTier.NORMAL && oldFacing != getFacing()) {
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
            }
            portFlagsApplied = false;
        }
    }

    /** Syncs the visual port flags on the block state with the side configuration (small machine only). */
    private void updatePortFlags() {
        if (tier != OsmoticGeneratorTier.NORMAL || level == null || level.isClientSide) {
            return;
        }
        BlockState state = getBlockState();
        BlockState updated = state
                .setValue(OsmoticGeneratorBlock.PORT_NORTH, hasAnyMode(Direction.NORTH))
                .setValue(OsmoticGeneratorBlock.PORT_SOUTH, hasAnyMode(Direction.SOUTH))
                .setValue(OsmoticGeneratorBlock.PORT_EAST, hasAnyMode(Direction.EAST))
                .setValue(OsmoticGeneratorBlock.PORT_WEST, hasAnyMode(Direction.WEST))
                .setValue(OsmoticGeneratorBlock.PORT_UP, hasAnyMode(Direction.UP))
                .setValue(OsmoticGeneratorBlock.PORT_DOWN, hasAnyMode(Direction.DOWN));
        if (!updated.equals(state)) {
            level.setBlock(worldPosition, updated, Block.UPDATE_ALL);
        }
    }

    private boolean hasAnyMode(Direction side) {
        return getSideMode(side, CapabilityType.ENERGY) != SideMode.NONE
                || getSideMode(side, CapabilityType.FLUID) != SideMode.NONE
                || getSideMode(side, CapabilityType.ITEM) != SideMode.NONE;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, OsmoticGeneratorBlockEntity be) {
        be.tickServer();
    }

    private void tickServer() {
        if (tier == OsmoticGeneratorTier.LARGE) {
            if (boundingRetryCounter-- <= 0) {
                boundingRetryCounter = 19;
                boundingChecked = OsmoticGeneratorBlock.placeBoundingBlocks(level, worldPosition);
            }
            if (!boundingChecked) {
                return;
            }
        }
        if (!portFlagsApplied && tier == OsmoticGeneratorTier.NORMAL) {
            updatePortFlags();
            portFlagsApplied = true;
        }

        int powerPerTick = getCurrentGenerationFe();
        if (powerPerTick > 0) {
            if (!cycleActive) {
                brineTank.drain(BRINE_PER_CYCLE, IFluidHandler.FluidAction.EXECUTE);
                cycleActive = true;
                progress = 0;
            }
            // Older active saves already paid for brine but still owe the membrane wear.
            if (cyclePower == 0) {
                cyclePower = powerPerTick;
                damageInstalledMembranes();
            }
            energy.setEnergy(energy.getEnergyStored() + powerPerTick);
            if (++progress >= tier.getCycleTicks()) {
                progress = 0;
                cycleActive = false;
                control.cycleFinished();
                cyclePower = 0;
                waterTank.fill(new FluidStack(Fluids.WATER, WATER_PER_CYCLE), IFluidHandler.FluidAction.EXECUTE);
                insertSaltInternal(SALT_PER_CYCLE);
            }
            setChanged();
        }

        ejectEnergy();
    }

    private void damageInstalledMembranes() {
        for (int i = 0; i < getMembraneSlotCount(); i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (isMembrane(stack) && stack.isDamageableItem()) {
                int nextDamage = stack.getDamageValue() + 1;
                if (nextDamage >= stack.getMaxDamage()) {
                    itemHandler.setStackInSlot(i, ItemStack.EMPTY);
                } else {
                    ItemStack updated = stack.copy();
                    updated.setDamageValue(nextDamage);
                    itemHandler.setStackInSlot(i, updated);
                }
            }
        }
    }

    /**
     * Generation power per tick:
     * base * avgMembraneMultiplier * (count > 1 ? 1 + 0.25 * count : 1).
     * Mixed membrane tiers use the arithmetic mean of all installed membranes' multipliers.
     */
    private int getPowerPerTick() {
        int count = 0;
        double multSum = 0.0D;
        double advancedMult = tier.getAdvancedMultiplier();
        for (int i = 0; i < getMembraneSlotCount(); i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (MekMGTags.isAdvancedMembrane(stack)) {
                count++;
                multSum += advancedMult;
            } else if (MekMGTags.isMembrane(stack)) {
                count++;
                multSum += 1.0D;
            }
        }
        if (count == 0) {
            return 0;
        }
        double avgMembraneMult = multSum / count;
        double countMult = count > 1 ? 1.0D + 0.25D * count : 1.0D;
        double rawPower = tier.getEnergyPerTick() * avgMembraneMult * countMult;
        return (int) Math.min(Integer.MAX_VALUE, Math.max(1L, Math.round(rawPower)));
    }

    private boolean canAcceptOutputs(int powerPerTick) {
        return (long) waterTank.getFluidAmount() + WATER_PER_CYCLE <= waterTank.getCapacity()
                && canOutputSalt()
                && (long) energy.getEnergyStored() + powerPerTick <= energy.getMaxEnergyStored();
    }

    /** Current generation rate in FE/t while actively generating, or 0 when idle/paused. */
    public int getCurrentGenerationFe() {
        if (control.paused()) return 0;
        if (tier == OsmoticGeneratorTier.LARGE && !boundingChecked) {
            return 0;
        }
        if (!cycleActive && brineTank.getFluidAmount() < BRINE_PER_CYCLE) {
            return 0;
        }
        int power = cyclePower > 0 ? cyclePower : getPowerPerTick();
        // A reloaded config can request more than this machine's entire buffer.
        int powerPerTick = Math.min(power, energy.getMaxEnergyStored());
        return powerPerTick > 0 && canAcceptOutputs(powerPerTick) ? powerPerTick : 0;
    }

    private boolean canOutputSalt() {
        Item salt = getSaltItem();
        if (salt == null) {
            return false;
        }
        ItemStack existing = itemHandler.getStackInSlot(getSaltSlotIndex());
        return existing.isEmpty()
                || (existing.is(salt) && existing.getCount() + SALT_PER_CYCLE <= existing.getMaxStackSize());
    }

    private void insertSaltInternal(int count) {
        Item salt = getSaltItem();
        if (salt == null || count <= 0) {
            return;
        }
        int saltSlot = getSaltSlotIndex();
        ItemStack existing = itemHandler.getStackInSlot(saltSlot);
        if (existing.isEmpty()) {
            itemHandler.setStackInSlot(saltSlot, new ItemStack(salt, count));
        } else if (existing.is(salt)) {
            ItemStack updated = existing.copy();
            updated.grow(count);
            itemHandler.setStackInSlot(saltSlot, updated);
        }
    }

    private int getMaxEnergyOutputPerTick() {
        int maxSlots = getMembraneSlotCount();
        double maxCountMult = maxSlots > 1 ? 1.0D + 0.25D * maxSlots : 1.0D;
        long maxGen = Math.round(tier.getAdvancedEnergyPerTick() * maxCountMult);
        return (int) Math.min(maxGen * 2L, Integer.MAX_VALUE);
    }

    private void ejectEnergy() {
        if (level == null || level.isClientSide || energy.getEnergyStored() <= 0) {
            return;
        }
        int maxOutput = Math.min(energy.getEnergyStored(), getMaxEnergyOutputPerTick());
        if (maxOutput <= 0) {
            return;
        }
        if (tier == OsmoticGeneratorTier.LARGE) {
            Direction facing = getFacing();
            Direction back = facing.getOpposite();
            BlockPos targetPos = worldPosition.relative(back, 2);
            pushEnergyTo(targetPos, facing, maxOutput);
        } else {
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
    }

    private int pushEnergyTo(BlockPos targetPos, Direction targetFace, int maxSend) {
        if (level == null || maxSend <= 0 || !level.isInWorldBounds(targetPos) || !level.isLoaded(targetPos)) {
            return 0;
        }
        IEnergyStorage receiver = level.getCapability(Capabilities.EnergyStorage.BLOCK, targetPos, targetFace);
        if (receiver == null || !receiver.canReceive()) {
            return 0;
        }
        int available = energy.extractEnergy(maxSend, true);
        if (available <= 0) {
            return 0;
        }
        int accepted = receiver.receiveEnergy(available, false);
        if (accepted > 0) {
            energy.extractEnergy(accepted, false);
            return accepted;
        }
        return 0;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(tier == OsmoticGeneratorTier.LARGE
                ? "block.mekmg.large_osmotic_generator"
                : "block.mekmg.osmotic_generator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new OsmoticGeneratorMenu(id, inv, this);
    }

    @Nullable
    public IEnergyStorage getEnergyCapability(@Nullable Direction side) {
        if (side == null) {
            return readOnlyEnergy;
        }
        if (tier == OsmoticGeneratorTier.LARGE) {
            return null;
        }
        return getSideMode(side, CapabilityType.ENERGY) == SideMode.OUTPUT ? energy : null;
    }

    @Nullable
    public IFluidHandler getFluidCapability(@Nullable Direction side) {
        if (side == null) {
            return readOnlyFluidHandler;
        }
        if (tier == OsmoticGeneratorTier.LARGE) {
            return null;
        }
        SideMode mode = getSideMode(side, CapabilityType.FLUID);
        if (mode == SideMode.INPUT) {
            return brineInputHandler;
        }
        if (mode == SideMode.OUTPUT) {
            return waterOutputHandler;
        }
        return null;
    }

    @Nullable
    public IItemHandler getItemCapability(@Nullable Direction side) {
        if (side == null) {
            return readOnlyItemHandler;
        }
        if (tier == OsmoticGeneratorTier.LARGE) {
            return null;
        }
        return getSideMode(side, CapabilityType.ITEM) == SideMode.OUTPUT ? saltOutputHandler : null;
    }

    /**
     * Offset capability routing for the large osmotic generator's 3x3x2 bounding blocks.
     * Ports are fixed relative to facing on the lower layer (y == 0):
     * back-center (ENERGY), left-center (brine FLUID), right-front (water FLUID), right-back (salt ITEM).
     */
    @Nullable
    public IEnergyStorage getOffsetEnergyCapability(@Nullable Direction side, Vec3i offset) {
        if (tier != OsmoticGeneratorTier.LARGE) {
            return null;
        }
        if (side == null) {
            return readOnlyEnergy;
        }
        if (offset.getY() != 0) {
            return null;
        }
        Direction back = getFacing().getOpposite();
        if (offset.getX() == back.getStepX() && offset.getZ() == back.getStepZ() && side == back) {
            return energy;
        }
        return null;
    }

    @Nullable
    public IFluidHandler getOffsetFluidCapability(@Nullable Direction side, Vec3i offset) {
        if (tier != OsmoticGeneratorTier.LARGE) {
            return null;
        }
        if (side == null) {
            return readOnlyFluidHandler;
        }
        if (offset.getY() != 0) {
            return null;
        }
        Direction facing = getFacing();
        Direction left = facing.getClockWise();
        Direction right = facing.getCounterClockWise();
        int dx = offset.getX();
        int dz = offset.getZ();
        if (dx == left.getStepX() && dz == left.getStepZ() && side == left) {
            return brineInputHandler;
        }
        if (dx == right.getStepX() + facing.getStepX() && dz == right.getStepZ() + facing.getStepZ() && side == right) {
            return waterOutputHandler;
        }
        return null;
    }

    @Nullable
    public IItemHandler getOffsetItemCapability(@Nullable Direction side, Vec3i offset) {
        if (tier != OsmoticGeneratorTier.LARGE) {
            return null;
        }
        if (side == null) {
            return readOnlyItemHandler;
        }
        if (offset.getY() != 0) {
            return null;
        }
        Direction facing = getFacing();
        Direction back = facing.getOpposite();
        Direction right = facing.getCounterClockWise();
        int dx = offset.getX();
        int dz = offset.getZ();
        if (dx == right.getStepX() + back.getStepX() && dz == right.getStepZ() + back.getStepZ() && side == right) {
            return saltOutputHandler;
        }
        return null;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (energy.getEnergyStored() > 0) {
            components.set(MekMGDataComponents.STORED_ENERGY.get(), energy.getEnergyStored());
        }
        if (!brineTank.isEmpty()) {
            components.set(MekMGDataComponents.BRINE_TANK.get(), SimpleFluidContent.copyOf(brineTank.getFluid()));
        }
        if (!waterTank.isEmpty()) {
            components.set(MekMGDataComponents.WATER_TANK.get(), SimpleFluidContent.copyOf(waterTank.getFluid()));
        }
        NonNullList<ItemStack> items = NonNullList.withSize(itemHandler.getSlots(), ItemStack.EMPTY);
        boolean hasItem = false;
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            ItemStack stack = itemHandler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                items.set(i, stack.copy());
                hasItem = true;
            }
        }
        if (hasItem) {
            components.set(MekMGDataComponents.MACHINE_ITEMS.get(), ItemContainerContents.fromItems(items));
        }
        if (tier == OsmoticGeneratorTier.NORMAL) {
            int[] flat = flattenSideConfig();
            List<Integer> list = new ArrayList<>(flat.length);
            for (int v : flat) {
                list.add(v);
            }
            components.set(MekMGDataComponents.SIDE_CONFIG.get(), list);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        Integer stored = input.get(MekMGDataComponents.STORED_ENERGY.get());
        if (stored != null) {
            energy.setEnergySilently(stored);
        }
        SimpleFluidContent brine = input.get(MekMGDataComponents.BRINE_TANK.get());
        if (brine != null && !brine.isEmpty()) {
            brineTank.setFluid(brine.copy());
        }
        SimpleFluidContent water = input.get(MekMGDataComponents.WATER_TANK.get());
        if (water != null && !water.isEmpty()) {
            waterTank.setFluid(water.copy());
        }
        ItemContainerContents items = input.get(MekMGDataComponents.MACHINE_ITEMS.get());
        if (items != null) {
            NonNullList<ItemStack> list = NonNullList.withSize(getTotalSlots(), ItemStack.EMPTY);
            items.copyInto(list);
            for (int i = 0; i < list.size() && i < itemHandler.getSlots(); i++) {
                itemHandler.setStackInSlot(i, list.get(i));
            }
        }
        if (tier == OsmoticGeneratorTier.NORMAL) {
            List<Integer> cfg = input.get(MekMGDataComponents.SIDE_CONFIG.get());
            if (cfg != null) {
                int[] arr = new int[Math.min(18, cfg.size())];
                for (int i = 0; i < arr.length; i++) {
                    arr[i] = cfg.get(i);
                }
                loadSideConfig(arr);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putInt("Progress", progress);
        tag.putBoolean("CycleActive", cycleActive);
        control.save(tag);
        tag.putInt("CyclePower", cyclePower);
        tag.put("Brine", brineTank.writeToNBT(registries, new CompoundTag()));
        tag.put("Water", waterTank.writeToNBT(registries, new CompoundTag()));
        tag.put("Items", itemHandler.serializeNBT(registries));
        if (tier == OsmoticGeneratorTier.NORMAL) {
            tag.putIntArray(TAG_SIDE_CONFIG, flattenSideConfig());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.setEnergySilently(tag.getInt("Energy"));
        cycleActive = tag.getBoolean("CycleActive");
        control.load(tag);
        cyclePower = cycleActive ? Math.max(0, tag.getInt("CyclePower")) : 0;
        progress = cycleActive ? Math.max(0, tag.getInt("Progress")) : 0;
        brineTank.readFromNBT(registries, tag.getCompound("Brine"));
        waterTank.readFromNBT(registries, tag.getCompound("Water"));
        itemHandler.deserializeNBT(registries, tag.getCompound("Items"));
        migrateInventorySizeIfNeeded();
        if (tier == OsmoticGeneratorTier.NORMAL && tag.contains(TAG_SIDE_CONFIG)) {
            loadSideConfig(tag.getIntArray(TAG_SIDE_CONFIG));
        }
    }

    /** Preserves slot contents when loading legacy 2-slot LARGE generator saves into the 5-slot layout. */
    private void migrateInventorySizeIfNeeded() {
        int expected = getTotalSlots();
        int actual = itemHandler.getSlots();
        if (actual == expected) {
            return;
        }
        ItemStack[] oldStacks = new ItemStack[actual];
        for (int i = 0; i < actual; i++) {
            oldStacks[i] = itemHandler.getStackInSlot(i).copy();
        }
        itemHandler.setSize(expected);
        if (actual == 2 && expected == 5) {
            itemHandler.setStackInSlot(0, oldStacks[0]);
            itemHandler.setStackInSlot(getSaltSlotIndex(), oldStacks[1]);
        } else {
            int copyLen = Math.min(actual, expected);
            for (int i = 0; i < copyLen; i++) {
                itemHandler.setStackInSlot(i, oldStacks[i]);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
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

    private class ReadOnlyFluidHandler implements IFluidHandler {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            return tank == 0 ? brineTank.getFluid() : waterTank.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? brineTank.getCapacity() : waterTank.getCapacity();
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            if (tank == 0) {
                Fluid brine = getBrineFluid();
                return brine != null && stack.getFluid() == brine;
            }
            return stack.getFluid() == Fluids.WATER;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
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

    private class FluidPortHandler implements IFluidHandler {
        private final boolean input;

        FluidPortHandler(boolean input) {
            this.input = input;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            return input ? brineTank.getFluid() : waterTank.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return input ? brineTank.getCapacity() : waterTank.getCapacity();
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            if (input) {
                Fluid brine = getBrineFluid();
                return brine != null && stack.getFluid() == brine;
            }
            return stack.getFluid() == Fluids.WATER;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            Fluid brine = getBrineFluid();
            if (!input || resource.isEmpty() || brine == null || resource.getFluid() != brine) {
                return 0; // input port only accepts brine
            }
            return brineTank.fill(resource, action);
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            if (input || resource.isEmpty() || resource.getFluid() != waterTank.getFluid().getFluid()) {
                return FluidStack.EMPTY;
            }
            return waterTank.drain(resource, action);
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            if (input) {
                return FluidStack.EMPTY; // output port only
            }
            return waterTank.drain(maxDrain, action);
        }
    }

    private class ItemOutputHandler implements IItemHandler {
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
            return stack; // output port: no insertion
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == getSaltSlotIndex() ? itemHandler.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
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

    public static class OsmoticEnergyStorage extends EnergyStorage {

        private final Runnable onChanged;

        public OsmoticEnergyStorage(int capacity, int maxTransfer) {
            this(capacity, maxTransfer, () -> {
            });
        }

        public OsmoticEnergyStorage(int capacity, int maxTransfer, Runnable onChanged) {
            super(capacity, 0, maxTransfer);
            this.onChanged = onChanged;
        }

        public void setEnergy(int energy) {
            int clamped = Math.max(0, Math.min(capacity, energy));
            if (this.energy != clamped) {
                this.energy = clamped;
                onChanged.run();
            }
        }

        void setEnergySilently(int energy) {
            this.energy = Math.max(0, Math.min(capacity, energy));
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            int extracted = super.extractEnergy(maxExtract, simulate);
            if (!simulate && extracted > 0) {
                onChanged.run();
            }
            return extracted;
        }
    }
}
