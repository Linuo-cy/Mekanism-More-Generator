package mekmg.machine;

import java.util.function.IntSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;

public abstract class GeneratorMenu extends AbstractContainerMenu {
    private RunControl control;
    private DataSlot mode;

    protected GeneratorMenu(MenuType<?> type, int id) {
        super(type, id);
    }

    protected final void bindControl(RunControl control) {
        this.control = control;
        mode = syncValue(() -> control == null ? 0 : control.mode().ordinal());
    }

    protected final DataSlot syncValue(IntSupplier serverValue) {
        return addDataSlot(new DataSlot() {
            private int synced = -1;
            @Override public int get() { return synced < 0 ? serverValue.getAsInt() : synced; }
            @Override public void set(int value) { synced = value; }
        });
    }

    public final RunControl.Mode mode() {
        return RunControl.Mode.values()[mode.get()];
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        return player.containerMenu == this && !player.isSpectator() && !player.level().isClientSide
                && control != null && stillValid(player) && control.click(button);
    }
}
