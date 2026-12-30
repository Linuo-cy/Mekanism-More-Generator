package mekmg.machine;

import java.util.List;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.datamaps.IMekanismDataMapTypes;
import mekmg.Config;
import mekmg.MekMG;
import mekmg.chem.MekChemicals;
import mekmg.item.MekMGItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekMG.MODID)
@PrefixGameTestTemplate(false)
public class GeneratorGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);

    private static OsmoticGeneratorBlockEntity place(GameTestHelper test, boolean large) {
        test.setBlock(CENTER, large ? MekMGMachines.LARGE_OSMOTIC_GENERATOR.get() : MekMGMachines.OSMOTIC_GENERATOR.get());
        var machine = (OsmoticGeneratorBlockEntity) test.getBlockEntity(CENTER);
        machine.brineTank.fill(new FluidStack(OsmoticGeneratorBlockEntity.getBrineFluid(), 100), IFluidHandler.FluidAction.EXECUTE);
        machine.itemHandler.setStackInSlot(0, new ItemStack(MekMGItems.ION_EXCHANGE_MEMBRANE.get()));
        return machine;
    }

    private static void tick(OsmoticGeneratorBlockEntity machine, int count) {
        for (int i = 0; i < count; i++) {
            OsmoticGeneratorBlockEntity.serverTick(machine.getLevel(), machine.getBlockPos(), machine.getBlockState(), machine);
        }
    }

    @GameTest(template = "empty")
    public static void lastUseSurvivesReload(GameTestHelper test) {
        var registries = test.getLevel().registryAccess();
        var machine = place(test, false);
        test.assertTrue(machine.tier.getEnergyPerTick() == 2250 && machine.tier.getAdvancedEnergyPerTick() == 4500, "Small power");
        var membrane = machine.itemHandler.getStackInSlot(0).copy();
        membrane.setDamageValue(membrane.getMaxDamage() - 1);
        machine.itemHandler.setStackInSlot(0, membrane);
        tick(machine, 1);
        test.assertTrue(machine.itemHandler.getStackInSlot(0).isEmpty(), "Last use was not charged at start");
        test.assertTrue(machine.getBrineAmount() == 0 && machine.isMembraneLocked(), "Batch was not started");
        machine.loadWithComponents(machine.saveWithoutMetadata(registries), registries);
        tick(machine, machine.getCycleTicks() - 1);
        test.assertTrue(machine.getEnergyStored() == machine.getCycleTicks() * machine.tier.getEnergyPerTick(), "Lost generation");
        test.assertTrue(machine.getWaterAmount() == 100 && machine.itemHandler.getStackInSlot(1).getCount() == 1, "Missing outputs");
        test.assertTrue(!machine.isMembraneLocked(), "Slot remained locked");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void blockedStructureAndMixedMembranes(GameTestHelper test) {
        var registries = test.getLevel().registryAccess();
        test.setBlock(CENTER.east(), Blocks.STONE);
        var machine = place(test, true);
        var advanced = new ItemStack(MekMGItems.ADVANCED_ION_EXCHANGE_MEMBRANE.get());
        advanced.setDamageValue(advanced.getMaxDamage() - 1);
        machine.itemHandler.setStackInSlot(1, advanced);
        tick(machine, 20);
        test.assertTrue(machine.getBrineAmount() == 100 && machine.getEnergyStored() == 0, "Blocked structure ran");
        test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 0, "Blocked structure consumed durability");
        test.setBlock(CENTER.east(), Blocks.AIR);
        tick(machine, 1);
        test.assertTrue(machine.getEnergyStored() == 1_350_000 && machine.itemHandler.getStackInSlot(1).isEmpty(), "Wrong mixed power");
        machine.loadWithComponents(machine.saveWithoutMetadata(registries), registries);
        tick(machine, machine.getCycleTicks() - 1);
        test.assertTrue(machine.getEnergyStored() == 1_350_000 * machine.getCycleTicks(), "Power changed during cycle");
        test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 1, "Duplicate membrane wear");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void legacyCycleResumesOnce(GameTestHelper test) {
        var registries = test.getLevel().registryAccess();
        var machine = place(test, false);
        CompoundTag old = machine.saveWithoutMetadata(registries);
        old.putBoolean("CycleActive", true);
        old.putInt("Progress", 1);
        old.remove("CyclePower");
        machine.loadWithComponents(old, registries);
        machine.energy.setEnergy(machine.getEnergyCapacity());
        tick(machine, 1);
        test.assertTrue(machine.getProgress() == 1, "Full buffer did not pause");
        machine.energy.setEnergy(0);
        tick(machine, 1);
        machine.loadWithComponents(machine.saveWithoutMetadata(registries), registries);
        tick(machine, 1);
        test.assertTrue(machine.getBrineAmount() == 100, "Legacy cycle charged twice for brine");
        test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 1, "Incorrect legacy wear");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void generationCappedAtBuffer(GameTestHelper test) {
        int previousCapacity = Config.normalEnergyCapacity;
        try {
            Config.normalEnergyCapacity = 500;
            var machine = place(test, false);
            tick(machine, 2);
            test.assertTrue(machine.getEnergyStored() == 500 && machine.getProgress() == 1, "Wrong buffer cap or pause");
            test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 1, "Unexpected durability cost");
        } finally {
            Config.normalEnergyCapacity = previousCapacity;
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void partialSaltTransfer(GameTestHelper test) {
        var machine = place(test, false);
        var salt = OsmoticGeneratorBlockEntity.getSaltItem();
        machine.itemHandler.setStackInSlot(1, new ItemStack(salt, 10));
        Player player = test.makeMockPlayer(GameType.SURVIVAL);
        var inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, new ItemStack(Items.STONE, 64));
        }
        inventory.setItem(0, new ItemStack(salt, 61));
        var menu = new OsmoticGeneratorMenu(1, inventory, machine);
        var chunk = test.getLevel().getChunkAt(machine.getBlockPos());
        chunk.setUnsaved(false);
        menu.quickMoveStack(player, 1);
        test.assertTrue(chunk.isUnsaved(), "Partial salt transfer was not marked for saving");
        test.assertTrue(inventory.getItem(0).getCount() == 64 && machine.itemHandler.getStackInSlot(1).getCount() == 7, "Incorrect remainder");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void chemicalsRecipesAndLootComponents(GameTestHelper test) {
        var level = test.getLevel();
        var recipes = level.getRecipeManager();
        for (String path : List.of(
                "osmotic_generator", "large_osmotic_generator",
                "centrifuging/benzene",
                "chemical_infusing/chlorosulfuric_acid", "chemical_infusing/ethylbenzene",
                "chemical_infusing/liquefied_coal", "chemical_infusing/polystyrene", "chemical_infusing/styrene",
                "dissolution/coal_slurry_from_hydrogen", "dissolution/coal_slurry_from_solvent", "dissolution/hydrogen_rich_solvent",
                "chemical_conversion/fluorine/from_block", "chemical_conversion/fluorine/from_dust", "chemical_conversion/fluorine/from_gem",
                "metallurgic_infusing/ion_exchange_membrane",
                "reaction/advanced_ion_exchange_membrane",
                "rotary/benzene", "rotary/polystyrene", "rotary/styrene")) {
            test.assertTrue(recipes.byKey(ResourceLocation.fromNamespaceAndPath(MekMG.MODID, path)).isPresent(),
                    "Missing recipe mekmg:" + path);
        }

        var fuelMap = IMekanismDataMapTypes.INSTANCE.chemicalFuel();
        var benzeneFuel = MekChemicals.BENZENE.getData(fuelMap);
        var ethylFuel = MekChemicals.ETHYLBENZENE.getData(fuelMap);
        var styreneFuel = MekChemicals.STYRENE.getData(fuelMap);
        var coalFuel = MekChemicals.LIQUEFIED_COAL.getData(fuelMap);
        test.assertTrue(benzeneFuel != null && benzeneFuel.burnTicks() == 40 && benzeneFuel.energyPerTick() == 850L, "Benzene fuel");
        test.assertTrue(ethylFuel != null && ethylFuel.burnTicks() == 45 && ethylFuel.energyPerTick() == 870L, "Ethylbenzene fuel");
        test.assertTrue(styreneFuel != null && styreneFuel.burnTicks() == 50 && styreneFuel.energyPerTick() == 700L, "Styrene fuel");
        test.assertTrue(coalFuel != null && coalFuel.burnTicks() == 80 && coalFuel.energyPerTick() == 2175L, "Liquefied coal fuel");
        test.assertTrue(MekanismAPI.CHEMICAL_REGISTRY.containsKey(MekChemicals.FLUORINE.getId()), "Missing fluorine");

        var machine = place(test, false);
        machine.energy.setEnergy(12345);
        machine.waterTank.fill(new FluidStack(Fluids.WATER, 250), IFluidHandler.FluidAction.EXECUTE);
        machine.setSideMode(RelativeSide.TOP, OsmoticGeneratorBlockEntity.CapabilityType.ENERGY, OsmoticGeneratorBlockEntity.SideMode.OUTPUT);
        var drops = machine.getBlockState().getDrops(new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(machine.getBlockPos()))
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.IRON_PICKAXE))
                .withOptionalParameter(LootContextParams.BLOCK_ENTITY, machine));
        test.assertTrue(drops.size() == 1, "Expected single machine drop");
        test.setBlock(CENTER.north(), MekMGMachines.OSMOTIC_GENERATOR.get());
        var restored = (OsmoticGeneratorBlockEntity) test.getBlockEntity(CENTER.north());
        restored.applyComponentsFromItemStack(drops.get(0));
        test.assertTrue(restored.getEnergyStored() == 12345
                && restored.getBrineAmount() == 100
                && restored.getWaterAmount() == 250
                && restored.itemHandler.getStackInSlot(0).is(MekMGItems.ION_EXCHANGE_MEMBRANE.get())
                && restored.getSideMode(RelativeSide.TOP, OsmoticGeneratorBlockEntity.CapabilityType.ENERGY) == OsmoticGeneratorBlockEntity.SideMode.OUTPUT,
                "Loot components did not round-trip");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void osmoticRunControl(GameTestHelper test) {
        var l = test.getLevel();
        var machine = place(test, false);
        Player player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(machine.getBlockPos()));
        var menu = new OsmoticGeneratorMenu(1, player.getInventory(), machine);
        test.assertTrue(!menu.clickMenuButton(player, 0), "Unopened menu controlled machine");
        player.containerMenu = menu;
        test.assertTrue(!menu.clickMenuButton(player, 2), "Unsupported button");
        menu.clickMenuButton(player, 1);
        tick(machine, 2);
        test.assertTrue(machine.control.paused() && machine.getBrineAmount() == 100, "Idle schedule consumed brine");
        menu.clickMenuButton(player, 0);
        tick(machine, 3);
        menu.clickMenuButton(player, 0);
        machine.loadWithComponents(machine.saveWithoutMetadata(l.registryAccess()), l.registryAccess());
        tick(machine, 5);
        test.assertTrue(machine.getProgress() == 3 && machine.isMembraneLocked(), "Paused batch advanced");
        menu.clickMenuButton(player, 0);
        menu.clickMenuButton(player, 1);
        menu.clickMenuButton(player, 1);
        test.assertTrue(machine.control.mode() == RunControl.Mode.ENABLED, "Cancel failed");
        menu.clickMenuButton(player, 1);
        tick(machine, machine.getCycleTicks());
        test.assertTrue(machine.control.paused() && machine.getWaterAmount() == 100
                && machine.itemHandler.getStackInSlot(1).getCount() == 1, "Batch outputs lost");
        test.succeed();
    }
}
