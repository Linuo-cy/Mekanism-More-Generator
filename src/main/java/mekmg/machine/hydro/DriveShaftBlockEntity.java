package mekmg.machine.hydro;

import java.util.List;
import java.util.UUID;
import mekmg.item.RotorItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

public final class DriveShaftBlockEntity extends BlockEntity {
    public final HydroTier tier;
    private UUID link;
    private ItemStack rotor = ItemStack.EMPTY;
    private List<BlockPos> plane;
    private Direction orientation;
    private BlockPos obstruction;
    private boolean dirty = true;
    HydroMath.Water water = HydroMath.Water.DRY;
    private int visual = -1, speed;
    // Exact server-side speed in 1/1200 increments. Only whole percentages go to clients.
    private int spin;
    public float angle, previousAngle, velocity;

    public DriveShaftBlockEntity(BlockPos pos, BlockState state) {
        super(HydroRegistry.SHAFT_BE.get(), pos, state);
        tier = ((HydroBlock) state.getBlock()).tier;
    }

    Direction facing() { return getBlockState().getValue(HydroBlock.FACING); }
    BlockPos base() { return worldPosition.relative(facing().getOpposite(), tier.radius).below(tier.radius - 1); }
    boolean installed() { return !rotor.isEmpty(); }
    ItemStack rotor() { return rotor; }
    HydroIndex.Owner owner() { return new HydroIndex.Owner(worldPosition, link); }
    public int visual() { return visual; }
    public int speed() { return speed; }

    public int speedPercent() { return spin * 100 / HydroMath.FULL_SPEED; }

    int advanceSpeed(boolean running) {
        int next = running ? Math.min(HydroMath.FULL_SPEED, spin + 1) : Math.max(0, spin - HydroMath.BRAKE);
        if (spin != next) {
            spin = next;
            level.blockEntityChanged(worldPosition);
        }
        return spin;
    }
    void rescan() { dirty = true; }

    public List<BlockPos> occupiedPlane() {
        if (orientation != facing()) {
            orientation = facing();
            plane = tier.plane(worldPosition, orientation);
            dirty = true;
        }
        return plane;
    }

    boolean matches(HydroGeneratorBlockEntity machine) {
        return machine != null && !machine.isRemoved() && machine.getLevel() == level && tier == machine.tier
                && machine.id.equals(link) && machine.shaftPos().equals(worldPosition)
                && base().equals(machine.getBlockPos()) && facing() == machine.front();
    }

    void connect(HydroGeneratorBlockEntity machine) {
        link = machine.id;
        setChanged();
    }

    HydroGeneratorBlockEntity machine() {
        BlockPos pos = base();
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof HydroGeneratorBlockEntity g && matches(g)) return g;
        return null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        dirty = true;
        if (level instanceof ServerLevel server) server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    void verify(ServerLevel server) {
        if (!server.isLoaded(base())) {
            motion(0);
        } else if (machine() == null) {
            server.destroyBlock(worldPosition, true);
            return;
        }
        server.scheduleTick(worldPosition, getBlockState().getBlock(), 20);
    }

    private boolean ready(ServerLevel server) {
        var cells = occupiedPlane();
        return server.isLoaded(cells.get(0)) && server.isLoaded(cells.get(cells.size() - 1));
    }

    private void scan(ServerLevel server) {
        int sources = 0, flows = 0, falls = 0;
        obstruction = null;
        dirty = false;
        for (BlockPos p : occupiedPlane()) {
            if (p.equals(worldPosition)) continue;
            var s = server.getBlockState(p);
            if (!server.isInWorldBounds(p) || !server.getWorldBorder().isWithinBounds(p)
                    || !s.getCollisionShape(server, p).isEmpty()) {
                if (obstruction == null) obstruction = p;
                continue;
            }
            var fluid = s.getFluidState();
            if (!fluid.is(FluidTags.WATER)) continue;
            if (fluid.isSource()) sources++;
            else if (fluid.hasProperty(FlowingFluid.FALLING) && fluid.getValue(FlowingFluid.FALLING)) falls++;
            else flows++;
        }
        water = new HydroMath.Water(sources, flows, falls);
    }

    HydroStatus check(ServerLevel server, boolean installing) {
        if (!ready(server)) {
            dirty = true;
            water = HydroMath.Water.DRY;
            return HydroStatus.WAITING;
        }
        if (installing || dirty || (server.getGameTime() + worldPosition.hashCode()) % HydroConfig.INTERVAL.get() == 0) {
            scan(server);
        }
        if (installing && obstruction != null) return HydroStatus.BLOCKED;
        var conflict = HydroIndex.get(server).claim(server, owner(), occupiedPlane());
        if (conflict != null) return conflict;
        if (obstruction != null) return HydroStatus.BLOCKED;
        return !installing && water.total() == 0 ? HydroStatus.DRY : HydroStatus.RUNNING;
    }

    HydroStatus install(ServerLevel server, ItemStack stack) {
        if (machine() == null) return HydroStatus.STRUCTURE;
        if (installed() || !(stack.getItem() instanceof RotorItem item) || item.tier != tier) return HydroStatus.NO_ROTOR;
        if (item.remaining(stack) == 0) return HydroStatus.EXHAUSTED;
        var state = check(server, true);
        if (state == HydroStatus.RUNNING) {
            rotor = stack.copyWithCount(1);
            setChanged();
            motion(0);
        }
        return state;
    }

    ItemStack detach(ServerLevel server) {
        ItemStack result = rotor;
        rotor = ItemStack.EMPTY;
        spin = 0;
        if (link != null) HydroIndex.get(server).release(owner(), occupiedPlane());
        water = HydroMath.Water.DRY;
        setChanged();
        motion(0);
        return result;
    }

    InteractionResult use(ServerLevel server, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!server.mayInteract(player, worldPosition) || !player.mayUseItemAt(worldPosition, facing(), stack)) {
            return InteractionResult.FAIL;
        }
        Component message;
        if (stack.getItem() instanceof RotorItem item) {
            if (item.tier != tier) message = Component.translatable("hydro.mekmg.wrong_size");
            else if (installed()) message = Component.translatable("hydro.mekmg.occupied");
            else {
                var status = install(server, stack);
                if (status == HydroStatus.RUNNING) {
                    if (!player.getAbilities().instabuild) stack.shrink(1);
                    message = Component.translatable("hydro.mekmg.installed", rotor.getHoverName());
                } else if (status == HydroStatus.BLOCKED) {
                    message = Component.translatable("hydro.mekmg.obstruction", obstruction.toShortString());
                } else message = status.text();
            }
        } else if (!stack.isEmpty()) return InteractionResult.PASS;
        else if (!installed()) message = HydroStatus.NO_ROTOR.text();
        else if (player.isShiftKeyDown()) {
            ItemStack result = detach(server);
            if (!player.addItem(result)) {
                net.minecraft.world.Containers.dropItemStack(server, worldPosition.getX(), worldPosition.getY(),
                        worldPosition.getZ(), result);
            }
            return InteractionResult.CONSUME;
        } else {
            RotorItem item = (RotorItem) rotor.getItem();
            message = rotor.getHoverName().copy().append("  ").append(Component.translatable("hydro.mekmg.life",
                    item.material.efficiency(), item.remaining(rotor), item.material.life()));
        }
        player.displayClientMessage(message, true);
        return InteractionResult.CONSUME;
    }

    void motion(int target) {
        int material = rotor.getItem() instanceof RotorItem item ? item.material.ordinal() : -1;
        if (material == visual && speed == target) return;
        visual = material;
        speed = target;
        if (!isRemoved() && level.getBlockState(worldPosition).is(getBlockState().getBlock())) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Material", visual);
        tag.putInt("Speed", speed);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        visual = tag.getInt("Material");
        speed = tag.getInt("Speed");
        if (speed < 0 || visual < 0) {
            velocity = 0;
            previousAngle = angle;
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider lookupProvider) {
        if (packet.getTag() != null) handleUpdateTag(packet.getTag(), lookupProvider);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (link != null) tag.putUUID("Link", link);
        tag.putInt("RotorSpeed", spin);
        if (installed()) tag.put("Rotor", rotor.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        link = tag.hasUUID("Link") ? tag.getUUID("Link") : null;
        rotor = tag.contains("Rotor") ? ItemStack.parseOptional(registries, tag.getCompound("Rotor")) : ItemStack.EMPTY;
        spin = installed() ? Math.max(0, Math.min(HydroMath.FULL_SPEED, tag.getInt("RotorSpeed"))) : 0;
        dirty = true;
    }
}
