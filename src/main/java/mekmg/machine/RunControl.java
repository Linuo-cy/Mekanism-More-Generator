package mekmg.machine;

import java.util.function.BooleanSupplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Run policy belongs to the machine, independent of missing inputs or full buffers. */
public final class RunControl {
    public enum Mode { ENABLED, PAUSED, FINISH_CYCLE }

    private final BlockEntity owner;
    private final BooleanSupplier activeCycle;
    private Mode mode = Mode.ENABLED;

    public RunControl(BlockEntity owner, BooleanSupplier activeCycle) {
        this.owner = owner;
        this.activeCycle = activeCycle;
    }

    public Mode mode() { return mode; }
    public boolean paused() { return mode == Mode.PAUSED; }

    public boolean click(int button) {
        if (button == 0) {
            mode = paused() ? Mode.ENABLED : Mode.PAUSED;
        } else if (button == 1 && activeCycle != null && !paused()) {
            if (mode == Mode.FINISH_CYCLE) mode = Mode.ENABLED;
            else mode = activeCycle.getAsBoolean() ? Mode.FINISH_CYCLE : Mode.PAUSED;
        } else {
            return false;
        }
        owner.setChanged();
        return true;
    }

    public void cycleFinished() {
        if (mode == Mode.FINISH_CYCLE) mode = Mode.PAUSED;
    }

    public void save(CompoundTag tag) {
        tag.putString("RunMode", mode.name());
    }

    public void load(CompoundTag tag) {
        mode = switch (tag.getString("RunMode")) {
            case "PAUSED" -> Mode.PAUSED;
            case "FINISH_CYCLE" -> activeCycle != null && activeCycle.getAsBoolean() ? Mode.FINISH_CYCLE : Mode.PAUSED;
            default -> Mode.ENABLED;
        };
    }
}
