package mekmg;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

@Mod.EventBusSubscriber(modid = MekMG.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Config {

    public static final int DEFAULT_NORMAL_ENERGY_PER_TICK = 2_250;
    public static final int DEFAULT_NORMAL_ENERGY_CAPACITY = 120_000_000;
    public static final int DEFAULT_NORMAL_TANK_CAPACITY = 10_000;
    public static final int DEFAULT_NORMAL_CYCLE_TICKS = 200;

    public static final int DEFAULT_LARGE_ENERGY_PER_TICK = 600_000;
    public static final int DEFAULT_LARGE_ENERGY_CAPACITY = 480_000_000;
    public static final int DEFAULT_LARGE_TANK_CAPACITY = 100_000;
    public static final int DEFAULT_LARGE_CYCLE_TICKS = 20;

    public static final double DEFAULT_ADVANCED_MEMBRANE_MULTIPLIER = 2.0D;
    private static final int MAX_ADVANCED_MULTIPLIER = 100;
    // Leave room for the maximum membrane multiplier and the large generator's 4-slot bonus.
    private static final int MAX_NORMAL_BASE_FE = Integer.MAX_VALUE / MAX_ADVANCED_MULTIPLIER;
    private static final int MAX_LARGE_BASE_FE = MAX_NORMAL_BASE_FE / 2;

    public static final int DEFAULT_FUEL_CELL_ENERGY_CAPACITY = 200_000_000;
    public static final int DEFAULT_FUEL_CELL_TANK_CAPACITY = 16_000;
    public static final int DEFAULT_FUEL_CELL_CYCLE_TICKS = 100;
    public static final int DEFAULT_FUEL_CELL_FUEL_PER_TICK = 1;
    public static final int DEFAULT_FUEL_CELL_OXYGEN_PER_TICK = 2;
    public static final int DEFAULT_FUEL_CELL_MAX_FUEL_HEAT = 15_000;
    public static final int DEFAULT_FUEL_CELL_POWER_MULTIPLIER = 25;
    public static final double DEFAULT_FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER = 1.2D;
    public static final double DEFAULT_FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER = 1.5D;

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.IntValue NORMAL_ENERGY_PER_TICK;
    private static final ForgeConfigSpec.IntValue NORMAL_ENERGY_CAPACITY;
    private static final ForgeConfigSpec.IntValue NORMAL_TANK_CAPACITY;
    private static final ForgeConfigSpec.IntValue NORMAL_CYCLE_TICKS;

    private static final ForgeConfigSpec.IntValue LARGE_ENERGY_PER_TICK;
    private static final ForgeConfigSpec.IntValue LARGE_ENERGY_CAPACITY;
    private static final ForgeConfigSpec.IntValue LARGE_TANK_CAPACITY;
    private static final ForgeConfigSpec.IntValue LARGE_CYCLE_TICKS;

    private static final ForgeConfigSpec.DoubleValue ADVANCED_MEMBRANE_MULTIPLIER;

    private static final ForgeConfigSpec.IntValue FUEL_CELL_ENERGY_CAPACITY;
    private static final ForgeConfigSpec.IntValue FUEL_CELL_TANK_CAPACITY;
    private static final ForgeConfigSpec.IntValue FUEL_CELL_CYCLE_TICKS;
    private static final ForgeConfigSpec.IntValue FUEL_CELL_FUEL_PER_TICK;
    private static final ForgeConfigSpec.IntValue FUEL_CELL_OXYGEN_PER_TICK;
    private static final ForgeConfigSpec.IntValue FUEL_CELL_MAX_FUEL_HEAT;
    private static final ForgeConfigSpec.IntValue FUEL_CELL_POWER_MULTIPLIER;
    private static final ForgeConfigSpec.DoubleValue FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER;
    private static final ForgeConfigSpec.DoubleValue FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER;

    static {
        BUILDER.comment("Osmotic Generator settings").push("osmotic_generator");

        NORMAL_ENERGY_PER_TICK = BUILDER
                .comment("Base power in FE/t. Final generation per tick is capped at the machine's energy capacity.")
                .defineInRange("normalEnergyPerTick", DEFAULT_NORMAL_ENERGY_PER_TICK, 1, MAX_NORMAL_BASE_FE);
        NORMAL_ENERGY_CAPACITY = BUILDER
                .comment("Maximum stored energy of the Osmotic Generator in FE.")
                .defineInRange("normalEnergyCapacity", DEFAULT_NORMAL_ENERGY_CAPACITY, 1, Integer.MAX_VALUE);
        NORMAL_TANK_CAPACITY = BUILDER
                .comment("Fluid tank capacity of the Osmotic Generator in mB.")
                .defineInRange("normalTankCapacity", DEFAULT_NORMAL_TANK_CAPACITY, 100, Integer.MAX_VALUE);
        NORMAL_CYCLE_TICKS = BUILDER
                .comment("Ticks required by the Osmotic Generator to process 100 mB of brine.")
                .defineInRange("normalCycleTicks", DEFAULT_NORMAL_CYCLE_TICKS, 1, Integer.MAX_VALUE);

        LARGE_ENERGY_PER_TICK = BUILDER
                .comment("Large generator base power in FE/t. Final generation per tick is capped at its energy capacity.")
                .defineInRange("largeEnergyPerTick", DEFAULT_LARGE_ENERGY_PER_TICK, 1, MAX_LARGE_BASE_FE);
        LARGE_ENERGY_CAPACITY = BUILDER
                .comment("Maximum stored energy of the Large Osmotic Generator in FE.")
                .defineInRange("largeEnergyCapacity", DEFAULT_LARGE_ENERGY_CAPACITY, 1, Integer.MAX_VALUE);
        LARGE_TANK_CAPACITY = BUILDER
                .comment("Fluid tank capacity of the Large Osmotic Generator in mB.")
                .defineInRange("largeTankCapacity", DEFAULT_LARGE_TANK_CAPACITY, 100, Integer.MAX_VALUE);
        LARGE_CYCLE_TICKS = BUILDER
                .comment("Ticks required by the Large Osmotic Generator to process 100 mB of brine.")
                .defineInRange("largeCycleTicks", DEFAULT_LARGE_CYCLE_TICKS, 1, Integer.MAX_VALUE);

        ADVANCED_MEMBRANE_MULTIPLIER = BUILDER
                .comment("Generation multiplier applied when an Advanced Ion Exchange Membrane is installed.")
                .defineInRange("advancedMembraneMultiplier", DEFAULT_ADVANCED_MEMBRANE_MULTIPLIER, 1.0D, MAX_ADVANCED_MULTIPLIER);

        BUILDER.pop();

        BUILDER.comment("Fuel Cell Generator settings").push("fuel_cell_generator");

        FUEL_CELL_ENERGY_CAPACITY = BUILDER
                .comment("Maximum stored energy of the Fuel Cell Generator in FE.")
                .defineInRange("energyCapacity", DEFAULT_FUEL_CELL_ENERGY_CAPACITY, 1, Integer.MAX_VALUE);
        FUEL_CELL_TANK_CAPACITY = BUILDER
                .comment("Capacity of each chemical tank (fuel and oxygen) of the Fuel Cell Generator in mB.")
                .defineInRange("tankCapacity", DEFAULT_FUEL_CELL_TANK_CAPACITY, 1, Integer.MAX_VALUE);
        FUEL_CELL_CYCLE_TICKS = BUILDER
                .comment("Ticks per Fuel Cell Generator cycle (default 100 ticks = 5 seconds). Consumes 1 membrane durability at cycle start.")
                .defineInRange("cycleTicks", DEFAULT_FUEL_CELL_CYCLE_TICKS, 1, Integer.MAX_VALUE);
        FUEL_CELL_FUEL_PER_TICK = BUILDER
                .comment("Combustible gas consumed per tick while generating (in mB).")
                .defineInRange("fuelPerTick", DEFAULT_FUEL_CELL_FUEL_PER_TICK, 1, Integer.MAX_VALUE);
        FUEL_CELL_OXYGEN_PER_TICK = BUILDER
                .comment("Oxygen gas consumed per tick while generating (in mB).")
                .defineInRange("oxygenPerTick", DEFAULT_FUEL_CELL_OXYGEN_PER_TICK, 1, Integer.MAX_VALUE);
        FUEL_CELL_MAX_FUEL_HEAT = BUILDER
                .comment("Cap applied to the fuel's Gas-Burning Generator heat value b (in FE/s) in Pa = min(b, maxHeat) * mult * C.")
                .defineInRange("maxFuelHeatFePerSec", DEFAULT_FUEL_CELL_MAX_FUEL_HEAT, 1, Integer.MAX_VALUE);
        FUEL_CELL_POWER_MULTIPLIER = BUILDER
                .comment("Power multiplier in Pa = min(b, maxHeat) * mult * C.")
                .defineInRange("powerMultiplier", DEFAULT_FUEL_CELL_POWER_MULTIPLIER, 1, 1000);
        FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER = BUILDER
                .comment("Coefficient C for normal membranes in the Fuel Cell Generator.")
                .defineInRange("normalMembraneMultiplier", DEFAULT_FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER, 0.1D, 100.0D);
        FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER = BUILDER
                .comment("Coefficient C for advanced membranes in the Fuel Cell Generator.")
                .defineInRange("advancedMembraneMultiplier", DEFAULT_FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER, 0.1D, 100.0D);

        BUILDER.pop();
    }

    static final ForgeConfigSpec SPEC = BUILDER.build();

    public static int normalEnergyPerTick = DEFAULT_NORMAL_ENERGY_PER_TICK;
    public static int normalEnergyCapacity = DEFAULT_NORMAL_ENERGY_CAPACITY;
    public static int normalTankCapacity = DEFAULT_NORMAL_TANK_CAPACITY;
    public static int normalCycleTicks = DEFAULT_NORMAL_CYCLE_TICKS;

    public static int largeEnergyPerTick = DEFAULT_LARGE_ENERGY_PER_TICK;
    public static int largeEnergyCapacity = DEFAULT_LARGE_ENERGY_CAPACITY;
    public static int largeTankCapacity = DEFAULT_LARGE_TANK_CAPACITY;
    public static int largeCycleTicks = DEFAULT_LARGE_CYCLE_TICKS;

    public static double advancedMembraneMultiplier = DEFAULT_ADVANCED_MEMBRANE_MULTIPLIER;

    public static int fuelCellEnergyCapacity = DEFAULT_FUEL_CELL_ENERGY_CAPACITY;
    public static int fuelCellTankCapacity = DEFAULT_FUEL_CELL_TANK_CAPACITY;
    public static int fuelCellCycleTicks = DEFAULT_FUEL_CELL_CYCLE_TICKS;
    public static int fuelCellFuelPerTick = DEFAULT_FUEL_CELL_FUEL_PER_TICK;
    public static int fuelCellOxygenPerTick = DEFAULT_FUEL_CELL_OXYGEN_PER_TICK;
    public static int fuelCellMaxFuelHeat = DEFAULT_FUEL_CELL_MAX_FUEL_HEAT;
    public static int fuelCellPowerMultiplier = DEFAULT_FUEL_CELL_POWER_MULTIPLIER;
    public static double fuelCellNormalMembraneMultiplier = DEFAULT_FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER;
    public static double fuelCellAdvancedMembraneMultiplier = DEFAULT_FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER;

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC || event instanceof ModConfigEvent.Unloading) {
            return;
        }
        normalEnergyPerTick = NORMAL_ENERGY_PER_TICK.get();
        normalEnergyCapacity = NORMAL_ENERGY_CAPACITY.get();
        normalTankCapacity = NORMAL_TANK_CAPACITY.get();
        normalCycleTicks = NORMAL_CYCLE_TICKS.get();

        largeEnergyPerTick = LARGE_ENERGY_PER_TICK.get();
        largeEnergyCapacity = LARGE_ENERGY_CAPACITY.get();
        largeTankCapacity = LARGE_TANK_CAPACITY.get();
        largeCycleTicks = LARGE_CYCLE_TICKS.get();

        advancedMembraneMultiplier = ADVANCED_MEMBRANE_MULTIPLIER.get();

        fuelCellEnergyCapacity = FUEL_CELL_ENERGY_CAPACITY.get();
        fuelCellTankCapacity = FUEL_CELL_TANK_CAPACITY.get();
        fuelCellCycleTicks = FUEL_CELL_CYCLE_TICKS.get();
        fuelCellFuelPerTick = FUEL_CELL_FUEL_PER_TICK.get();
        fuelCellOxygenPerTick = FUEL_CELL_OXYGEN_PER_TICK.get();
        fuelCellMaxFuelHeat = FUEL_CELL_MAX_FUEL_HEAT.get();
        fuelCellPowerMultiplier = FUEL_CELL_POWER_MULTIPLIER.get();
        fuelCellNormalMembraneMultiplier = FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER.get();
        fuelCellAdvancedMembraneMultiplier = FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER.get();
    }
}
