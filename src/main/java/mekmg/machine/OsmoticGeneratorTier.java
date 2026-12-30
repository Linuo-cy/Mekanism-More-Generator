package mekmg.machine;

import mekmg.Config;

/**
 * Tier settings for the osmotic generators.
 */
public enum OsmoticGeneratorTier {
    NORMAL(
            Config.DEFAULT_NORMAL_CYCLE_TICKS,
            Config.DEFAULT_NORMAL_TANK_CAPACITY,
            Config.DEFAULT_NORMAL_ENERGY_PER_TICK,
            Config.DEFAULT_NORMAL_ENERGY_CAPACITY
    ),
    LARGE(
            Config.DEFAULT_LARGE_CYCLE_TICKS,
            Config.DEFAULT_LARGE_TANK_CAPACITY,
            Config.DEFAULT_LARGE_ENERGY_PER_TICK,
            Config.DEFAULT_LARGE_ENERGY_CAPACITY
    );

    /** Default ticks needed to process one 100 mB batch of brine. */
    public final int cycleTicks;
    /** Default maximum capacity of each fluid tank, in mB. */
    public final int tankCapacity;
    /** Default base power output, in FE/t. Multiplied when an advanced membrane is installed. */
    public final int energyPerTick;
    /** Default maximum stored energy, in FE. */
    public final int energyCapacity;

    OsmoticGeneratorTier(int cycleTicks, int tankCapacity, int energyPerTick, int energyCapacity) {
        this.cycleTicks = cycleTicks;
        this.tankCapacity = tankCapacity;
        this.energyPerTick = energyPerTick;
        this.energyCapacity = energyCapacity;
    }

    public int getCycleTicks() {
        int configured = this == LARGE ? Config.largeCycleTicks : Config.normalCycleTicks;
        return configured > 0 ? configured : cycleTicks;
    }

    public int getTankCapacity() {
        int configured = this == LARGE ? Config.largeTankCapacity : Config.normalTankCapacity;
        return configured >= 100 ? configured : tankCapacity;
    }

    public int getEnergyPerTick() {
        int configured = this == LARGE ? Config.largeEnergyPerTick : Config.normalEnergyPerTick;
        return configured > 0 ? configured : energyPerTick;
    }

    public int getEnergyCapacity() {
        int configured = this == LARGE ? Config.largeEnergyCapacity : Config.normalEnergyCapacity;
        return configured > 0 ? configured : energyCapacity;
    }

    public double getAdvancedMultiplier() {
        double configured = Config.advancedMembraneMultiplier;
        return configured > 0.0D ? configured : Config.DEFAULT_ADVANCED_MEMBRANE_MULTIPLIER;
    }

    public int getAdvancedEnergyPerTick() {
        long scaled = Math.round(getEnergyPerTick() * getAdvancedMultiplier());
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, scaled));
    }
}
