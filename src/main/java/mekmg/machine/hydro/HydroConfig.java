package mekmg.machine.hydro;

import java.util.EnumMap;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

public final class HydroConfig {
    static final EnumMap<HydroTier, IntValue> POWER = new EnumMap<>(HydroTier.class);
    static final EnumMap<HydroTier, IntValue> CAPACITY = new EnumMap<>(HydroTier.class);
    static final EnumMap<RotorMaterial, IntValue> EFFICIENCY = new EnumMap<>(RotorMaterial.class);
    static final EnumMap<RotorMaterial, IntValue> LIFE = new EnumMap<>(RotorMaterial.class);
    public static final IntValue SOURCE, FLOW, FALL, THRESHOLD, INTERVAL;
    public static final ModConfigSpec SPEC;

    static {
        var b = new ModConfigSpec.Builder().push("hydro");
        for (var tier : HydroTier.values()) {
            b.push(tier == HydroTier.SMALL ? "small" : "large");
            POWER.put(tier, b.defineInRange("power", tier.defaultPower, 1, Integer.MAX_VALUE / 2));
            CAPACITY.put(tier, b.defineInRange("capacity", tier.defaultCapacity, 1, Integer.MAX_VALUE));
            b.pop();
        }
        for (var m : RotorMaterial.values()) {
            b.push(m.id);
            EFFICIENCY.put(m, b.defineInRange("efficiency", m.defaultEfficiency, 1, 100));
            LIFE.put(m, b.defineInRange("durability", m.defaultLife, 1, 100_000_000));
            b.pop();
        }
        SOURCE = b.defineInRange("source", 100, 1, 10000);
        FLOW = b.defineInRange("flow", 125, 1, 10000);
        FALL = b.defineInRange("fall", 150, 1, 10000);
        THRESHOLD = b.defineInRange("threshold", 125, 1, 10000);
        INTERVAL = b.defineInRange("scanTicks", 20, 1, 1200);
        SPEC = b.pop().build();
    }

    public static int best() {
        int best = 1;
        for (var value : EFFICIENCY.values()) best = Math.max(best, value.get());
        return best;
    }

    private HydroConfig() {}
}
