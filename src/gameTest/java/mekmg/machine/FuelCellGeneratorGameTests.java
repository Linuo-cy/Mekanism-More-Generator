package mekmg.machine;

import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.datamaps.IMekanismDataMapTypes;
import mekmg.Config;
import mekmg.MekMG;
import mekmg.MekMGTags;
import mekmg.chem.MekChemicals;
import mekmg.item.MekMGItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekMG.MODID)
@PrefixGameTestTemplate(false)
public class FuelCellGeneratorGameTests {

    private static final BlockPos CENTER = new BlockPos(2, 1, 2);

    private static Holder<Chemical> chemical(String namespace, String path) {
        ResourceKey<Chemical> key = ResourceKey.create(MekanismAPI.CHEMICAL_REGISTRY_NAME,
                ResourceLocation.fromNamespaceAndPath(namespace, path));
        return MekanismAPI.CHEMICAL_REGISTRY.getHolder(key)
                .orElseThrow(() -> new AssertionError("Missing chemical " + namespace + ":" + path));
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
        var level = test.getLevel();
        var worldPos = machine.getBlockPos();

        Holder<Chemical> hydrogen = chemical("mekanism", "hydrogen");
        Holder<Chemical> ethene = chemical("mekanism", "ethene");
        Holder<Chemical> oxygen = chemical("mekanism", "oxygen");
        Holder<Chemical> benzene = MekChemicals.BENZENE;
        Holder<Chemical> ethylbenzene = MekChemicals.ETHYLBENZENE;
        Holder<Chemical> styrene = MekChemicals.STYRENE;
        Holder<Chemical> liquefiedCoal = MekChemicals.LIQUEFIED_COAL;
        Holder<Chemical> polystyrene = MekChemicals.POLYSTYRENE;

        // #mek:combustible_chemicals contents
        test.assertTrue(hydrogen.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Hydrogen missing from tag");
        test.assertTrue(ethene.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Ethene missing from tag");
        test.assertTrue(benzene.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Benzene missing from tag");
        test.assertTrue(ethylbenzene.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Ethylbenzene missing from tag");
        test.assertTrue(styrene.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Styrene missing from tag");
        test.assertTrue(liquefiedCoal.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Liquefied coal missing from tag");
        test.assertTrue(!oxygen.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Oxygen should not be combustible");
        test.assertTrue(!polystyrene.is(MekMGTags.Chemicals.COMBUSTIBLE_CHEMICALS), "Polystyrene should not be combustible");

        // Chemical handler on default LEFT input side
        Direction left = RelativeSide.LEFT.getDirection(machine.getFacing());
        IChemicalHandler chemHandler = level.getCapability(FuelCellGeneratorBlockEntity.CHEMICAL_CAP, worldPos, left);
        test.assertTrue(chemHandler != null, "Missing CHEMICAL capability on LEFT");
        test.assertTrue(chemHandler.getChemicalTanks() == 2, "Expected 2 chemical tanks");
        test.assertTrue(chemHandler.getChemicalTankCapacity(0) == 16_000L
                && chemHandler.getChemicalTankCapacity(1) == 16_000L, "Tank capacity must be 16000 mB");

        // Oxygen routed to oxygen tank, capped at 16,000 mB
        ChemicalStack oxRem = chemHandler.insertChemical(new ChemicalStack(oxygen, 20_000L), Action.EXECUTE);
        test.assertTrue(oxRem.getAmount() == 4_000L && machine.getOxygenAmount() == 16_000L, "Oxygen fill/cap mismatch");

        // Fuel routed to fuel tank, capped at 16,000 mB
        ChemicalStack fuelRem = chemHandler.insertChemical(new ChemicalStack(hydrogen, 20_000L), Action.EXECUTE);
        test.assertTrue(fuelRem.getAmount() == 4_000L && machine.getFuelAmount() == 16_000L, "Fuel fill/cap mismatch");

        // Non-combustible rejected
        ChemicalStack polyRem = chemHandler.insertChemical(new ChemicalStack(polystyrene, 1_000L), Action.EXECUTE);
        test.assertTrue(polyRem.getAmount() == 1_000L, "Non-combustible chemical should be rejected");

        // External extraction blocked
        test.assertTrue(chemHandler.extractChemical(0, 100L, Action.EXECUTE).isEmpty(), "Fuel tank must not allow external extract");
        test.assertTrue(chemHandler.extractChemical(1, 100L, Action.EXECUTE).isEmpty(), "Oxygen tank must not allow external extract");

        // Membrane slot must NOT be exposed for external automation on any side
        for (Direction side : Direction.values()) {
            test.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, worldPos, side) == null,
                    "External ITEM_HANDLER must not be exposed on " + side);
        }

        // Null side exposes read-only capabilities
        test.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, worldPos, null) != null, "Null ITEM cap missing");
        test.assertTrue(level.getCapability(FuelCellGeneratorBlockEntity.CHEMICAL_CAP, worldPos, null) != null, "Null CHEMICAL cap missing");
        test.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK, worldPos, null) != null, "Null ENERGY cap missing");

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
        Holder<Chemical> hydrogen = chemical("mekanism", "hydrogen");
        Holder<Chemical> ethene = chemical("mekanism", "ethene");
        Holder<Chemical> benzene = MekChemicals.BENZENE;
        Holder<Chemical> ethylbenzene = MekChemicals.ETHYLBENZENE;
        Holder<Chemical> styrene = MekChemicals.STYRENE;
        Holder<Chemical> liquefiedCoal = MekChemicals.LIQUEFIED_COAL;

        double cNorm = Config.DEFAULT_FUEL_CELL_NORMAL_MEMBRANE_MULTIPLIER; // 1.2
        double cAdv = Config.DEFAULT_FUEL_CELL_ADVANCED_MEMBRANE_MULTIPLIER; // 1.5

        // Hydrogen: 1t * 80 FE/t = 80 -> 2,400 / 3,000
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(hydrogen, cNorm) == 2_400, "Hydrogen normal power");
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(hydrogen, cAdv) == 3_000, "Hydrogen advanced power");

        // Ethene: Fuel data map is added by MekanismGenerators; check exact value if present or safe 0 if absent
        if (ethene.getData(IMekanismDataMapTypes.INSTANCE.chemicalFuel()) != null) {
            test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethene, cNorm) == 338_400, "Ethene normal power");
            test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethene, cAdv) == 423_000, "Ethene advanced power");
        } else {
            test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(ethene, cNorm) == 0, "Ethene without fuel data should yield 0");
        }

        // Benzene: 40t * 340 FE/t = 13,600 -> 408,000 / 510,000
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(benzene, cNorm) == 408_000, "Benzene normal power");
        test.assertTrue(FuelCellGeneratorBlockEntity.computePowerPerTick(benzene, cAdv) == 510_000, "Benzene advanced power");

        // Styrene: 50t * 280 FE/t = 14,000 -> 420,000 / 525,000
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
        var registries = test.getLevel().registryAccess();
        var machine = place(test);
        machine.fuelTank.setStack(new ChemicalStack(MekChemicals.BENZENE, 1_000L));
        machine.oxygenTank.setStack(new ChemicalStack(chemical("mekanism", "oxygen"), 1_000L));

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
        machine.loadWithComponents(machine.saveWithoutMetadata(registries), registries);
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
        Holder<Chemical> liquefiedCoal = MekChemicals.LIQUEFIED_COAL;
        Holder<Chemical> oxygen = chemical("mekanism", "oxygen");

        machine.fuelTank.setStack(new ChemicalStack(liquefiedCoal, 10L));
        machine.oxygenTank.setStack(new ChemicalStack(oxygen, 20L));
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
        machine.oxygenTank.setStack(new ChemicalStack(oxygen, 1L));
        tick(machine, 5);
        test.assertTrue(machine.getStatus() == FuelCellGeneratorBlockEntity.Status.NO_OXYGEN, "Expected NO_OXYGEN");
        test.assertTrue(machine.getProgress() == 5 && machine.getFuelAmount() == 5L && machine.getOxygenAmount() == 1L,
                "Low oxygen did not pause cleanly");

        // Pause due to insufficient fuel (< 1 mB)
        machine.oxygenTank.setStack(new ChemicalStack(oxygen, 200L));
        machine.fuelTank.setEmpty();
        tick(machine, 5);
        test.assertTrue(machine.getStatus() == FuelCellGeneratorBlockEntity.Status.NO_FUEL, "Expected NO_FUEL");
        test.assertTrue(machine.getProgress() == 5 && machine.getOxygenAmount() == 200L, "Empty fuel did not pause cleanly");

        // Refill fuel and finish the remaining 95 ticks without double durability wear
        machine.fuelTank.setStack(new ChemicalStack(liquefiedCoal, 200L));
        tick(machine, 95);
        test.assertTrue(machine.getProgress() == 0 && !machine.isMembraneLocked(), "Resumed cycle did not finish");
        test.assertTrue(machine.getEnergyStored() == 95 * 562_500, "Wrong resumed energy");
        test.assertTrue(machine.getFuelAmount() == 105L && machine.getOxygenAmount() == 10L, "Wrong resumed consumption");
        test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 1, "Duplicate membrane wear on resume");

        test.succeed();
    }

    @GameTest(template = "empty")
    public static void fuelCellRecipeAndLootComponents(GameTestHelper test) {
        var level = test.getLevel();
        test.assertTrue(level.getRecipeManager()
                .byKey(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "fuel_cell_generator")).isPresent(),
                "Missing recipe mekmg:fuel_cell_generator");

        var machine = place(test);
        machine.energy.setEnergy(98765);
        machine.fuelTank.setStack(new ChemicalStack(MekChemicals.BENZENE, 1234L));
        machine.oxygenTank.setStack(new ChemicalStack(chemical("mekanism", "oxygen"), 5678L));
        machine.itemHandler.setStackInSlot(0, new ItemStack(MekMGItems.ADVANCED_ION_EXCHANGE_MEMBRANE.get()));
        machine.setSideMode(RelativeSide.TOP, FuelCellGeneratorBlockEntity.CapabilityType.GAS, FuelCellGeneratorBlockEntity.SideMode.INPUT);

        var drops = machine.getBlockState().getDrops(new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(machine.getBlockPos()))
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.IRON_PICKAXE))
                .withOptionalParameter(LootContextParams.BLOCK_ENTITY, machine));
        test.assertTrue(drops.size() == 1, "Expected single machine drop");

        test.setBlock(CENTER.north(), MekMGMachines.FUEL_CELL_GENERATOR.get());
        var restored = (FuelCellGeneratorBlockEntity) test.getBlockEntity(CENTER.north());
        restored.applyComponentsFromItemStack(drops.get(0));
        test.assertTrue(restored.getEnergyStored() == 98765
                && restored.getFuelAmount() == 1234L
                && restored.getOxygenAmount() == 5678L
                && restored.itemHandler.getStackInSlot(0).is(MekMGItems.ADVANCED_ION_EXCHANGE_MEMBRANE.get())
                && restored.getSideMode(RelativeSide.TOP, FuelCellGeneratorBlockEntity.CapabilityType.GAS) == FuelCellGeneratorBlockEntity.SideMode.INPUT,
                "Fuel cell loot components did not round-trip");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void fuelRunControl(GameTestHelper test) {
        var l = test.getLevel();
        var machine = place(test);
        machine.fuelTank.setStack(new ChemicalStack(MekChemicals.BENZENE, 1_000L));
        machine.oxygenTank.setStack(new ChemicalStack(chemical("mekanism", "oxygen"), 1_000L));

        machine.itemHandler.setStackInSlot(0, new ItemStack(MekMGItems.ION_EXCHANGE_MEMBRANE.get()));
        tick(machine, 10);
        machine.control.click(0);
        tick(machine, 50);
        test.assertTrue(machine.getProgress() == 10 && machine.getFuelAmount() == 990
                && machine.getOxygenAmount() == 980 && machine.getCurrentGenerationFe() == 0, "Fuel pause");
        machine.control.click(0);
        machine.control.click(1);
        machine.loadWithComponents(machine.saveWithoutMetadata(l.registryAccess()), l.registryAccess());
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
