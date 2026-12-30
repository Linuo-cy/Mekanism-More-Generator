package mekmg.machine.hydro;

import java.util.Locale;

public enum RotorMaterial {
    IRON(35, 3600), STEEL(55, 14400), REINFORCED_STEEL(75, 32400), REFINED_OBSIDIAN(95, 86400);

    public final String id;
    public final int defaultEfficiency, defaultLife;

    RotorMaterial(int efficiency, int life) {
        id = name().toLowerCase(Locale.ROOT);
        defaultEfficiency = efficiency;
        defaultLife = life;
    }

    public int efficiency() { return HydroConfig.SPEC.isLoaded() ? HydroConfig.EFFICIENCY.get(this).get() : defaultEfficiency; }
    public int life() { return HydroConfig.SPEC.isLoaded() ? HydroConfig.LIFE.get(this).get() : defaultLife; }
}
