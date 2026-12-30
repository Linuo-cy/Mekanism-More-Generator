package mekmg.machine.hydro;

import java.util.List;
import java.util.Map;
import mekanism.api.NBTConstants;
import mekanism.api.Upgrade;
import mekanism.api.chemical.gas.IGasHandler;
import mekanism.api.energy.IMekanismStrictEnergyHandler;
import mekanism.api.inventory.IMekanismInventory;
import mekmg.MekMG;
import mekmg.network.PacketHydro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(MekMG.MODID)
@PrefixGameTestTemplate(false)
public class HydroIntegrationTests {
    private static final BlockPos P = new BlockPos(5,3,6);

    private static ItemStack stack(String name, int count) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(name)), count);
    }

    private static void craft(GameTestHelper test, String pattern, String output, int count) {
        var grid = new TransientCraftingContainer(new HydroGeneratorMenu(1,
                test.makeMockSurvivalPlayer().getInventory(),test.absolutePos(P)),3,3);
        for (int i=0;i<9;i++) {
            grid.setItem(i,switch (pattern.charAt(i)) {
                case 'I' -> new ItemStack(Items.IRON_INGOT);
                case 'N' -> new ItemStack(Items.IRON_NUGGET);
                case 'C' -> new ItemStack(Items.COPPER_INGOT);
                case 'O' -> stack("mekanism:ingot_osmium",1);
                case 'F' -> new ItemStack(Items.FURNACE);
                case 'R' -> stack("mekmg:ingot_reinforced_steel",1);
                case 'K' -> stack("mekmg:block_reinforced_steel",1);
                case 'H' -> {
                    var machine = new ItemStack(HydroRegistry.SMALL.get());
                    machine.getOrCreateTagElement("BlockEntityTag").putInt("Energy", 100);
                    yield machine;
                }
                case 'A' -> stack("mekmg:osmotic_generator",1);
                case 'M' -> stack("mekanism:electrolytic_core",1);
                case 'U' -> stack("mekanism:ultimate_fluid_tank",1);
                case 'P' -> stack("mekanism:ultimate_control_circuit",1);
                case 'B' -> stack("mekanism:alloy_reinforced",1);
                case 'T' -> stack("mekanism:alloy_atomic",1);
                case 'Q' -> stack("mekanism:elite_control_circuit",1);
                case 'E' -> stack("mekanism:elite_energy_cube",1);
                default -> ItemStack.EMPTY;
            });
        }
        var recipes=test.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING,grid,test.getLevel());
        test.assertTrue(recipes.size()==1,"Ambiguous or missing recipe "+output+" "+recipes.size());
        var result=recipes.get(0).assemble(grid,test.getLevel().registryAccess());
        test.assertTrue(result.is(stack("mekmg:"+output,1).getItem()) && result.getCount()==count,output);
    }

    @GameTest(template="hydro")
    public static void craftingAndSync(GameTestHelper test) {
        craft(test,"ICICFCIOI","hydro_generator",1);
        craft(test," I NIN I ","drive_shaft",1);
        craft(test," I ICI I ","iron_rotor",1);
        craft(test,"RRRRRRRRR","block_reinforced_steel",1);
        craft(test,"    K    ","ingot_reinforced_steel",9);
        craft(test,"KHKHEHBQB","large_hydro_generator",1);
        craft(test,"AAATMTUPU","large_osmotic_generator",1);
        var packet=new PacketHydro(55,HydroStatus.RUNNING,9000000,10000000,3200000,555,95,86400,86400,1,2,3,24,25);
        FriendlyByteBuf b=new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            packet.encode(b);
            test.assertTrue(packet.equals(PacketHydro.decode(b)) && !b.isReadable(),"Telemetry truncation");
        } finally { b.release(); }
        test.succeed();
    }

    private static boolean placeBlock(Player player, ItemStack stack, BlockPos target, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(target).relative(face,0.5),face,target,false);
        return stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction();
    }

    @GameTest(template="hydro")
    public static void survivalPlacement(GameTestHelper test) {
        var level=test.getLevel();
        var p=test.absolutePos(P);
        var player=test.makeMockSurvivalPlayer();
        player.setYRot(0);
        player.setPos(Vec3.atCenterOf(p.north(4)));
        level.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(p.above().east(),Blocks.GLASS.defaultBlockState());
        var generator = new ItemStack(HydroRegistry.LARGE.get());
        test.assertTrue(!placeBlock(player,generator,p.below(),Direction.UP) && level.isEmptyBlock(p) && generator.getCount()==1,"Obstructed");
        level.removeBlock(p.above().east(),false);
        test.assertTrue(placeBlock(player,generator,p.below(),Direction.UP) && generator.isEmpty(),"Place large");
        var g=(HydroGeneratorBlockEntity)level.getBlockEntity(p);
        test.assertTrue(g.structure(level)==null && g.front()==Direction.NORTH,"Shape");
        var shaft=new ItemStack(HydroRegistry.LARGE_SHAFT.get(),2);
        var bearing=g.shaftPos().south();
        test.assertTrue(!placeBlock(player,shaft,bearing.east(),Direction.NORTH),"Wrong bearing");
        level.setBlockAndUpdate(g.shaftPos(),Blocks.WATER.defaultBlockState());
        test.assertTrue(placeBlock(player,shaft,bearing,Direction.NORTH) && shaft.getCount()==1,"Shaft");
        test.assertTrue(level.getFluidState(g.shaftPos()).isSource() && g.shaft()!=null,"Waterlogged");
        test.assertTrue(!placeBlock(player,shaft,g.shaftPos(),Direction.NORTH) && shaft.getCount()==1,"Extension");
        var wrong=stack("mekmg:iron_rotor",1);
        player.setItemInHand(InteractionHand.MAIN_HAND,wrong);
        g.shaft().use(level,player,InteractionHand.MAIN_HAND);
        test.assertTrue(wrong.getCount()==1 && !g.shaft().installed(),"Wrong size consumed");
        var rotor=stack("mekmg:large_iron_rotor",1);
        player.setItemInHand(InteractionHand.MAIN_HAND,rotor);
        g.shaft().use(level,player,InteractionHand.MAIN_HAND);
        test.assertTrue(rotor.isEmpty() && g.shaft().installed(),"Missing rotor");
        test.succeed();
    }

    private static BlockEntity compressor(GameTestHelper test, BlockPos p, boolean dust, boolean factory, int speed) {
        var block=ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("mekanism:"+
                (factory?"basic_compressing_factory":"osmium_compressor")));
        test.setBlock(p,block);
        var be=test.getBlockEntity(p);
        if (speed>0) {
            var nbt=be.saveWithoutMetadata();
            var upgrade=new CompoundTag();
            Upgrade.saveMap(Map.of(Upgrade.SPEED,speed),upgrade);
            nbt.put(NBTConstants.COMPONENT_UPGRADE,upgrade);
            be.load(nbt);
        }
        var slots=((IMekanismInventory)be).getInventorySlots(null);
        slots.get(0).setStack(stack(dust?"mekanism:dust_steel":"mekanism:ingot_steel",2));
        slots.get(factory?6:1).setStack(stack("mekanism:ingot_osmium",2));
        return be;
    }

    @GameTest(template="hydro",timeoutTicks=490)
    public static void steelProcessing(GameTestHelper test) {
        var machines=List.of(compressor(test,P,true,false,0),compressor(test,P.east(2),false,false,0),
                compressor(test,P.west(2),true,true,0),compressor(test,P.south(2),false,false,4));
        test.onEachTick(() -> {
            for (var machine : machines) {
                var energy=((IMekanismStrictEnergyHandler)machine).getEnergyContainers(null).get(0);
                energy.setEnergy(energy.getMaxEnergy());
            }
        });
        test.runAfterDelay(210,()->{
            for (int i=0;i<machines.size();i++) {
                var slots=((IMekanismInventory)machines.get(i)).getInventorySlots(null);
                test.assertTrue(slots.get(i==2?1:2).getCount()==(i==3?2:1),"First cycle "+i);
            }
        });
        test.runAfterDelay(425,()->{
            for (int i=0;i<machines.size();i++) {
                var machine=machines.get(i);
                var slots=((IMekanismInventory)machine).getInventorySlots(null);
                var out=slots.get(i==2?1:2).getStack();
                test.assertTrue(out.getCount()==2 && out.is(stack(i%2==0?"mekmg:dust_reinforced_steel":"mekmg:ingot_reinforced_steel",1).getItem()),"Batch "+i);
                var gas=machine.getCapability(CapabilityManager.get(new CapabilityToken<IGasHandler>() {})).orElseThrow(AssertionError::new);
                test.assertTrue(slots.get(i==2?6:1).isEmpty() && gas.getChemicalInTank(0).isEmpty(),"Osmium remainder "+i);
            }
            test.succeed();
        });
    }

    @GameTest(template="hydro")
    public static void sharedOutput(GameTestHelper test) {
        var level=test.getLevel();
        test.setBlock(P,HydroRegistry.SMALL.get());
        var g=(HydroGeneratorBlockEntity)test.getBlockEntity(P);
        var tag=g.saveWithoutMetadata();
        tag.putInt("Energy",200000);
        g.load(tag);
        var output=g.getCapability(ForgeCapabilities.ENERGY,Direction.SOUTH).orElseThrow(AssertionError::new);
        test.assertTrue(output.extractEnergy(1750,false)==1750,"External extraction");
        var cube=ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("mekanism:basic_energy_cube")).defaultBlockState();
        test.setBlock(P.south(),cube.setValue(cube.hasProperty(BlockStateProperties.FACING)
                ? BlockStateProperties.FACING : BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        var receiver=test.getBlockEntity(P.south()).getCapability(ForgeCapabilities.ENERGY,Direction.NORTH).orElseThrow(AssertionError::new);
        test.assertTrue(receiver.canReceive(),"Cube input face");
        g.tick(level);
        test.assertTrue(g.energy()==196800 && output.extractEnergy(1,false)==0 && receiver.getEnergyStored()==1450,
                "Push and pull "+g.energy()+" "+receiver.getEnergyStored());
        test.succeed();
    }
}
