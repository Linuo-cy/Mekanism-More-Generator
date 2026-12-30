package mekmg.machine.hydro;

import java.util.Locale;
import net.minecraft.network.chat.Component;

public enum HydroStatus {
    STRUCTURE, NO_SHAFT, NO_ROTOR, WAITING, CONFLICT, BLOCKED, DRY, FULL, RUNNING, EXHAUSTED, PAUSED;

    public Component text() {
        return Component.translatable("hydro.mekmg." + name().toLowerCase(Locale.ROOT));
    }
}
