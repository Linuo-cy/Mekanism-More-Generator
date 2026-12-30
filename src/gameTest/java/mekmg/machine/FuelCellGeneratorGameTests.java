package mekmg.machine;

import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.gas.IGasHandler;
import mekanism.api.chemical.gas.attribute.GasAttributes;
import mekmg.Config;
import mekmg.MekMG;
import mekmg.MekMGTags;
import mekmg.chem.MekChemicals;
import mekmg.item.MekMGItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekMG.MODID)
@PrefixGameTestTemplate(false)
public class FuelCellGeneratorGameTests {

    private static final BlockPos CENTER = new BlockPos(2, 1, 2);

    private static Gas gas(String namespace, String path) {
        Gas g = MekanismAPI.gasRegistry().getValue(ResourceLocation.fromNamespaceAndPath(namespace, path));
        if (g == null || g.isEmptyType()) {
            throw new AssertionError("Missing gas " + namespace + ":" + path);
        }
        return g;
    }

    private static FuelCellGeneratorBlockEntity place(GameTestHelper test) {
        test.setBlock(CENTER, MekMGMachines.FUEL_CELL_GENERATOR.get());
        return (FuelCellGeneratorBlockEntity) test.getBlockEntity(CENTER);
    }

    private static void tick(FuelCellGeneratorBlockEntity machine, int count) {
        for (int i = 0; i < count; i++) {
            FuelCellGeneratorBlockEntity.serverTick(machine.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
        }
    }

    @GameTest(template = "empty")
    public static void tagAndTankFiltering(GameTestHelper test) {
        var machine = place(test);
        Gas hydrogen = gas("mekanism", "hydrogen");
        Gas ethene = gas("mekanism", "ethene");
        Gas oxygen = gas("mekanism", "oxygen");
        Gas benzene = MekChemicals.BENZENE.get();
        Gas ethylbenzene = MekChemicals.ETHYLBENZENE.get();
        Gas styrene = MekChemicals.STYRENE.get();
        Gas liquefiedCoal = MekChemicals.LIQUEFIED_COAL.get();
        Gas polystyrene = MekChemicals.POLYSTYRENE.get();

        // #mek:combustible_chemicals contents
        test.assertTrue(hydrogen.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Hydrogen missing from tag");
        test.assertTrue(ethene.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Ethene missing from tag");
        test.assertTrue(benzene.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Benzene missing from tag");
        test.assertTrue(ethylbenzene.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Ethylbenzene missing from tag");
        test.assertTrue(styrene.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Styrene missing from tag");
        test.assertTrue(liquefiedCoal.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Liquefied coal missing from tag");
        test.assertTrue(!oxygen.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Oxygen should not be combustible");
        test.assertTrue(!polystyrene.is(MekMGTags.Gases.COMBUSTIBLE_CHEMICALS), "Polystyrene should not be combustible");

        // Gas handler on default LEFT input side
        Direction left = RelativeSide.LEFT.getDirection(machine.getFacing());
        IGasHandler gasHandler = machine.getCapability(FuelCellGeneratorBlockEntity.GAS_HANDLER_CAPABILITY, left)
                .orElseThrow(() -> new AssertionError("Missing GAS capability on LEFT"));
        test.assertTrue(gasHandler.getTanks() == 2, "Expected 2 gas tanks");
        test.assertTrue(gasHandler.getTankCapacity(0) == 16_000L && gasHandler.getTankCapacity(1) == 16_000L, "Tank capacity must be 16000 mB");

        // Oxygen routed to oxygen tank, capped at 16,000 mB
        GasStack oxRem = gasHandler.insertChemical(new GasStack(oxygen, 20_000L), Action.EXECUTE);
        test.assertTrue(oxRem.getAmount() == 4_000L && machine.getOxygenAmount() == 16_000L, "Oxygen fill/cap mismatch");

        // Fuel routed to fuel tank, capped at 16,000 mB
        GasStack fuelRem = gasHandler.insertChemical(new GasStack(hydrogen, 20_000L), Action.EXECUTE);
        test.assertTrue(fuelRem.getAmount() == 4_000L && machine.getFuelAmount() == 16_000L, "Fuel fill/cap mismatch");

        // Non-combustible rejected
        GasStack polyRem = gasHandler.insertChemical(new GasStack(polystyrene, 1_000L), Action.EXECUTE);
        test.assertTrue(polyRem.getAmount() == 1_000L, "Non-combustible gas should be rejected");

        // External extraction blocked
        test.assertTrue(gasHandler.extractChemical(0, 100L, Action.EXECUTE).isEmpty(), "Fuel tank must not allow external extract");
        test.assertTrue(gasHandler.extractChemical(1, 100L, Action.EXECUTE).isEmpty(), "Oxygen tank must not allow external extract");

        // Membrane slot must NOT be exposed for external automation on any side
        for (Direction side : Direction.values()) {
            test.assertTrue(!machine.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                    "External ITEM_HANDLER must not be exposed on " + side);
        }

        // Null side exposes read-only capabilities
        test.assertTrue(machine.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(), "Null ITEM cap missing");
        test.assertTrue(machine.getCapability(FuelCellGeneratorBlockEntity.GAS_HANDLER_CAPABILITY, null).isPresent(), "Null GAS cap missing");
        test.assertTrue(machine.getCapability(ForgeCapabilities.ENERGY, null).isPresent(), "Null ENERGY cap missing");

        // Membrane tag checks
        ItemStack normalMembrane = new ItemStack(MekMGItems.ION_EXCHANGE_MEMBRANE.get());
        ItemStack advMembrane = new ItemStack(MekMGItems.ADVANCED_ION_EXCHANGE_MEMBRANE.get());
        test.assertTrue(MekMGTags.isMembrane(normalMembrane) && !MekMGTags.isAdvancedMembrane(normalMembrane), "Normal membrane tag mismatch");
        test.assertTrue(MekMGTags.isMembrane(advMembrane) && MekMGTags.isAdvancedMembrane(advMembrane), "Advanced membrane tag mismatch");
        test.assertTrue(!MekMGTags.isMembrane(new ItemStack(Items.PAPER)), "Paper should not be a membrane");
        test.assertTrue(machine.itemHandler.isItemValid(0, normalMembrane) && machine.itemHandler.isItemValid(0, advMembrane), "Slot rejected membrane");
        test.assertTrue(!machine.itemHandler.isItemValid(0, new ItemStack(Items.PAPER)), "Slot accepted non-membrane");

        test.succeed();
    }

    @GameTest(template = "empty")
    public static void customFuelDensitiesAndPowerFormula(GameTestHelper test) {
        Gas hydrogen = gas("mekanism", "hydrogen");
        Gas ethene = gas("mekanism", "ethene");
        Gas benzene = MekChemicals.BENZENE.get();
        Gas ethylbenzene = MekChemicals.ETHYLBENZENE.get();
        Gas styrene = MekChemicals.STYRENE.get();
        Gas liquefiedCoal = MekChemicals.LIQUEFIED_COAL.get();

        // Verify corrected Fuel attributes on custom gases (energyPerTick = 850 / 870 / 700 / 2175 J/t)
        GasAttributes.Fuel benzFuel = benzene.get(GasAttributes.Fuel.class);
        GasAttributes.Fuel ethylFuel = ethylbenzene.get(GasAttributes.Fuel.class);
        GasAttributes.Fuel styrFuel = styrene.get(GasAttributes.Fuel.class);
        GasAttributes.Fuel coalFuel = liquefiedCoal.get(GasAttributes.Fuel.class);
        test.assertTrue(benzFuel != null && benzFuel.getBurnTicks() == 40 && benzFuel.getEnergyPerTick().longValue() == 850L, "Benzene fuel attr");
        test.assertTrue(ethylFuel != null && ethylFuel.getBurnTicks() == 45 && ethylFuel.getEnergyPerTick().longValue() == 870L, "Ethylbenzene fuel attr");
        test.assertTrue(styrFuel != null && styrFuel.getBurnTicks() == 50 && styrFuel.getEnergyPerTick().longValue() == 700L, "Styrene fuel attr");
        test.assertTrue(coalFuel != null && coalFuel.getBurnTicks() == 80 && coalFuel.getEnergyPerTick().longValue() == 2175L, "Liquefied coal fuel attr");

        double cNorm = Config.DEFAULT_FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER; // 1.2
        double cAdv = Config.DEFAULT_FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER; // 1.5

        // Pa = min(b, 15000) * 25 * C, where b = total FE per mB (accounting for burnTicks)
        // Hydrogen: 1t * 80 FE/t = 80 -> 2,400 / 3,000
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(hydrogen, cNorm) == 2_400, "Hydrogen normal power");
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(hydrogen, cAdv) == 3_000, "Hydrogen advanced power");

        // Ethene: Fuel attribute is added by MekanismGenerators; verify exact power when present, or safe 0 fallback when absent
        if (ethene.has(GasAttributes.Fuel.class)) {
            test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethene, cNorm) == 338_400, "Ethene normal power");
            test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethene, cAdv) == 423_000, "Ethene advanced power");
        } else {
            test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethene, cNorm) == 0, "Ethene without Fuel attr should safely yield 0");
        }

        // Benzene: 40t * 340 FE/t = 13,600 -> 408,000 / 510,000
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(benzene, cNorm) == 408_000, "Benzene normal power");
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(benzene, cAdv) == 510_000, "Benzene advanced power");

        // Styrene: 50t * 280 FE/t = 14,000 -> 420,000 / 525,000 (higher total heat than benzene due to longer burnTicks!)
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(styrene, cNorm) == 420_000, "Styrene normal power");
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(styrene, cAdv) == 525_000, "Styrene advanced power");

        // Ethylbenzene: 45t * 348 FE/t = 15,660 -> capped at 15,000 -> 450,000 / 562,500
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethylbenzene, cNorm) == 450_000, "Ethylbenzene normal cap");
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethylbenzene, cAdv) == 562_500, "Ethylbenzene advanced cap");

        // Liquefied coal: 80t * 870 FE/t = 69,600 -> capped at 15,000 -> 450,000 / 562,500
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(liquefiedCoal, cNorm) == 450_000, "Liquefied coal normal cap");
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(liquefiedCoal, cAdv) == 562_500, "Liquefied coal advanced cap");

        test.succeed();
    }

    @GameTest(template = "empty")
    public static void cycleConsumptionAndLastUseReload(GameTestHelper test) {
        var machine = place(test);
        machine.fuelTank.setStack(new GasStack(MekChemicals.BENZENE.get(), 1_000L));
        machine.oxygenTank.setStack(new GasStack(gas("mekanism", "oxygen"), 1_000L));

        ItemStack membrane = new ItemStack(MekMGItems.ION_EXCHANGE_MEMBRANE.get());
        membrane.setDamageValue(membrane.getMaxDamage() - 1);
        machine.itemHandler.setStackInSlot(0, membrane);

        // Tick 1: starts 5s (100-tick) cycle, consumes 1 durability (breaks membrane), consumes 1 mB fuel + 2 mB oxygen
        tick(machine, 1);
        test.assertTrue(machine.itemHandler.getStackInSlot(0).isEmpty(), "Last use should consume and break membrane at cycle start");
        test.assertTrue(machine.isMembraneLocked() && machine.getProgress() == 1, "Cycle did not start/lock");
        test.assertTrue(machine.getFuelAmount() == 999L && machine.getOxygenAmount() == 998L, "Wrong per-tick consumption");
        test.assertTrue(machine.getEnergyStored() == 408_000, "Wrong first tick generation");

        // Reload mid-cycle and complete remaining 99 ticks
        machine.load(machine.saveWithoutMetadata());
        tick(machine, 99);
        test.assertTrue(machine.getEnergyStored() == 100 * 408_000, "Wrong total cycle energy");
        test.assertTrue(machine.getFuelAmount() == 900L && machine.getOxygenAmount() == 800L, "Wrong total cycle consumption");
        test.assertTrue(machine.getProgress() == 0 && !machine.isMembraneLocked(), "Cycle did not finish/unlock");

        // Next tick without a membrane must stay idle
        tick(machine, 1);
        test.assertTrue(machine.getEnergyStored() == 100 * 408_000 && machine.getFuelAmount() == 900L, "Ran without membrane");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void pauseOnEnergyFullAndInsufficientReactants(GameTestHelper test) {
        var machine = place(test);
        Gas liquefiedCoal = MekChemicals.LIQUEFIED_COAL.get();
        Gas oxygen = gas("mekanism", "oxygen");

        machine.fuelTank.setStack(new GasStack(liquefiedCoal, 10L));
        machine.oxygenTank.setStack(new GasStack(oxygen, 20L));
        machine.itemHandler.setStackInSlot(0, new ItemStack(MekMGItems.ADVANCED_ION_EXCHANGE_MEMBRANE.get()));

        // Run 5 ticks (562,500 FE/t)
        tick(machine, 5);
        test.assertTrue(machine.getProgress() == 5, "Expected progress 5");
        test.assertTrue(machine.getEnergyStored() == 5 * 562_500, "Expected 5 ticks of capped advanced power");
        test.assertTrue(machine.getFuelAmount() == 5L && machine.getOxygenAmount() == 10L, "Expected 5 fuel / 10 oxygen left");
        test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 1, "Expected 1 durability consumed");

        // Pause due to full energy buffer
        machine.energy.setEnergy(machine.getEnergyCapacity() - 100);
        tick(machine, 5);
        test.assertTrue(machine.getStatus() == FuelCellGeneratorBlockEntity.Status.ENERGY_FULL, "Expected ENERGY_FULL");
        test.assertTrue(machine.getProgress() == 5 && machine.getFuelAmount() == 5L && machine.getOxygenAmount() == 10L,
                "Full buffer did not pause cleanly");

        // Pause due to insufficient oxygen (< 2 mB)
        machine.energy.setEnergy(0);
        machine.oxygenTank.setStack(new GasStack(oxygen, 1L));
        tick(machine, 5);
        test.assertTrue(machine.getStatus() == FuelCellGeneratorBlockEntity.Status.NO_OXYGEN, "Expected NO_OXYGEN");
        test.assertTrue(machine.getProgress() == 5 && machine.getFuelAmount() == 5L && machine.getOxygenAmount() == 1L,
                "Low oxygen did not pause cleanly");

        // Pause due to insufficient fuel (< 1 mB)
        machine.oxygenTank.setStack(new GasStack(oxygen, 200L));
        machine.fuelTank.setEmpty();
        tick(machine, 5);
        test.assertTrue(machine.getStatus() == FuelCellGeneratorBlockEntity.Status.NO_FUEL, "Expected NO_FUEL");
        test.assertTrue(machine.getProgress() == 5 && machine.getOxygenAmount() == 200L, "Empty fuel did not pause cleanly");

        // Refill fuel and finish the remaining 95 ticks without double durability wear
        machine.fuelTank.setStack(new GasStack(liquefiedCoal, 200L));
        tick(machine, 95);
        test.assertTrue(machine.getProgress() == 0 && !machine.isMembraneLocked(), "Resumed cycle did not finish");
        test.assertTrue(machine.getEnergyStored() == 95 * 562_500, "Wrong resumed energy");
        test.assertTrue(machine.getFuelAmount() == 105L && machine.getOxygenAmount() == 10L, "Wrong resumed consumption");
        test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 1, "Duplicate membrane wear on resume");

        test.succeed();
    }

    @GameTest(template = "empty")
    public static void fuelRunControl(GameTestHelper test) {
        var machine = place(test);
        machine.fuelTank.setStack(new GasStack(MekChemicals.BENZENE.get(), 1_000L));
        machine.oxygenTank.setStack(new GasStack(gas("mekanism", "oxygen"), 1_000L));

        machine.itemHandler.setStackInSlot(0, new ItemStack(MekMGItems.ION_EXCHANGE_MEMBRANE.get()));
        tick(machine, 10);
        machine.control.click(0);
        tick(machine, 50);
        test.assertTrue(machine.getProgress() == 10 && machine.getFuelAmount() == 990
                && machine.getOxygenAmount() == 980 && machine.getCurrentGenerationFe() == 0, "Fuel pause");
        machine.control.click(0);
        machine.control.click(1);
        machine.load(machine.saveWithoutMetadata());
        machine.energy.setEnergy(machine.getEnergyCapacity());
        tick(machine, 2);
        test.assertTrue(machine.getProgress() == 10 && machine.control.mode() == RunControl.Mode.FINISH_CYCLE,
                "Full buffer cleared pending stop");
        machine.energy.setEnergy(0);
        tick(machine, 100);
        test.assertTrue(machine.control.paused() && machine.getProgress() == 0 && machine.getFuelAmount() == 900
                && machine.getOxygenAmount() == 800 && machine.itemHandler.getStackInSlot(0).getDamageValue() == 1,
                "Scheduled pause failed to stop at cycle boundary");
        test.succeed();
    }
}
