package mekmg.machine;

import mekmg.Config;
import mekmg.MekMG;
import mekmg.item.MekMGItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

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
        var machine = place(test, false);
        test.assertTrue(machine.tier.getEnergyPerTick() == 2250 && machine.tier.getAdvancedEnergyPerTick() == 4500, "Small power");
        var membrane = machine.itemHandler.getStackInSlot(0).copy();
        membrane.setDamageValue(membrane.getMaxDamage() - 1);
        machine.itemHandler.setStackInSlot(0, membrane);
        tick(machine, 1);
        test.assertTrue(machine.itemHandler.getStackInSlot(0).isEmpty(), "Last use was not charged at start");
        test.assertTrue(machine.getBrineAmount() == 0 && machine.isMembraneLocked(), "Batch was not started");
        machine.load(machine.saveWithoutMetadata());
        tick(machine, machine.getCycleTicks() - 1);
        test.assertTrue(machine.getEnergyStored() == machine.getCycleTicks() * machine.tier.getEnergyPerTick(), "Lost generation");
        test.assertTrue(machine.getWaterAmount() == 100 && machine.itemHandler.getStackInSlot(1).getCount() == 1, "Missing outputs");
        test.assertTrue(!machine.isMembraneLocked(), "Slot remained locked");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void blockedStructureAndMixedMembranes(GameTestHelper test) {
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
        machine.load(machine.saveWithoutMetadata());
        tick(machine, machine.getCycleTicks() - 1);
        test.assertTrue(machine.getEnergyStored() == 1_350_000 * machine.getCycleTicks(), "Power changed during cycle");
        test.assertTrue(machine.itemHandler.getStackInSlot(0).getDamageValue() == 1, "Duplicate membrane wear");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void legacyCycleResumesOnce(GameTestHelper test) {
        var machine = place(test, false);
        CompoundTag old = machine.saveWithoutMetadata();
        old.putBoolean("CycleActive", true);
        old.putInt("Progress", 1);
        old.remove("CyclePower");
        machine.load(old);
        machine.energy.setEnergy(machine.getEnergyCapacity());
        tick(machine, 1);
        test.assertTrue(machine.getProgress() == 1, "Full buffer did not pause");
        machine.energy.setEnergy(0);
        tick(machine, 1);
        machine.load(machine.saveWithoutMetadata());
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
        Player player = test.makeMockSurvivalPlayer();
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
    public static void osmoticRunControl(GameTestHelper test) {
        var machine = place(test, false);
        Player player = test.makeMockSurvivalPlayer();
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
        machine.load(machine.saveWithoutMetadata());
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
