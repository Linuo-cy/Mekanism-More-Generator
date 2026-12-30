package mekmg.machine.hydro;

import mekmg.MekMG;
import mekmg.item.RotorItem;
import mekmg.machine.GeneratorMenu;
import mekmg.network.PacketHydro;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;

public final class HydroGeneratorMenu extends GeneratorMenu {
    private final HydroGeneratorBlockEntity generator;
    private final Player viewer;
    private PacketHydro data;
    private final DataSlot speed;

    public int speedPercent() { return speed.get(); }

    public HydroGeneratorMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        this(id, inventory, data.readBlockPos());
    }

    public HydroGeneratorMenu(int id, Inventory inventory, BlockPos pos) {
        super(HydroRegistry.MENU.get(), id);
        viewer = inventory.player;
        var level = viewer.level();
        generator = level.isLoaded(pos) && level.getBlockEntity(pos) instanceof HydroGeneratorBlockEntity be ? be : null;
        bindControl(generator == null ? null : generator.control);
        speed = syncValue(() -> {
            var shaft = generator == null ? null : generator.shaft();
            return shaft == null ? 0 : shaft.speedPercent();
        });
    }

    public PacketHydro data() { return data; }
    public void sync(PacketHydro snapshot) {
        if (snapshot.containerId() == containerId) data = snapshot;
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (!(viewer instanceof ServerPlayer player) || !stillValid(player)) return;
        var s = generator.shaft();
        var stack = s == null ? ItemStack.EMPTY : s.rotor();
        var rotor = stack.getItem() instanceof RotorItem r ? r : null;
        var w = s == null ? HydroMath.Water.DRY : s.water;
        var next = new PacketHydro(containerId, generator.status, generator.energy(), generator.tier.capacity(),
                generator.generation(), Item.getId(stack.getItem()), rotor == null ? 0 : rotor.material.efficiency(),
                rotor == null ? 0 : rotor.remaining(stack), rotor == null ? 0 : rotor.material.life(),
                w.sources(), w.flows(), w.falls(), generator.tier.cells,
                Math.min(100, Math.round(100F * w.weight() / generator.threshold())));
        if (!next.equals(data)) {
            data = next;
            MekMG.NETWORK.send(PacketDistributor.PLAYER.with(() -> player), next);
        }
    }

    @Override public boolean stillValid(Player player) {
        return generator != null && !generator.isRemoved() && player.level() == generator.getLevel()
                && player.level().isLoaded(generator.getBlockPos())
                && player.level().getBlockEntity(generator.getBlockPos()) == generator
                && player.distanceToSqr(generator.getBlockPos().getCenter()) <= 64;
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
