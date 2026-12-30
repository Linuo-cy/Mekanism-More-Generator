package mekmg;

import mekmg.chem.MekChemicals;
import mekmg.fluid.MekFluids;
import mekmg.item.MekMGItems;
import mekmg.machine.FuelCellGeneratorScreen;
import mekmg.machine.MekMGMachines;
import mekmg.machine.OsmoticGeneratorScreen;
import mekmg.machine.hydro.HydroConfig;
import mekmg.machine.hydro.HydroRegistry;
import mekmg.network.PacketFuelCellSideConfig;
import mekmg.network.PacketSideConfig;
import mekmg.network.PacketHydro;
import net.minecraftforge.network.NetworkDirection;
import mekmg.network.PacketSyncFuelCellData;
import mekmg.network.PacketSyncFuelCellSideConfig;
import mekmg.network.PacketSyncMachineData;
import mekmg.network.PacketSyncSideConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod(MekMG.MODID)
public class MekMG {

    public static final String MODID = "mekmg";
    private static final String PROTOCOL_VERSION = "4";
    public static final SimpleChannel NETWORK = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    public MekMG() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        // Register machines (blocks, block entities, menus)
        HydroRegistry.registerItems();
        MekMGMachines.BLOCKS.register(modEventBus);
        MekMGMachines.BLOCK_ENTITIES.register(modEventBus);
        MekMGMachines.MENUS.register(modEventBus);
        // Register items
        MekMGItems.ITEMS.register(modEventBus);
        // Register creative tab
        MekMGTabs.CREATIVE_TABS.register(modEventBus);
        // Register Mekanism chemicals (gases and infuse types)
        MekChemicals.GASES.register(modEventBus);
        MekChemicals.INFUSE_TYPES.register(modEventBus);
        // Register fluid types and fluids
        MekFluids.FLUID_TYPES.register(modEventBus);
        MekFluids.FLUIDS.register(modEventBus);

        int packetId = 0;
        NETWORK.registerMessage(packetId++, PacketSideConfig.class,
                PacketSideConfig::encode, PacketSideConfig::decode, PacketSideConfig::handle);
        NETWORK.registerMessage(packetId++, PacketSyncSideConfig.class,
                PacketSyncSideConfig::encode, PacketSyncSideConfig::decode, PacketSyncSideConfig::handle);
        NETWORK.registerMessage(packetId++, PacketSyncMachineData.class,
                PacketSyncMachineData::encode, PacketSyncMachineData::decode, PacketSyncMachineData::handle);
        NETWORK.registerMessage(packetId++, PacketHydro.class, PacketHydro::encode, PacketHydro::decode,
                PacketHydro::handle, java.util.Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        NETWORK.registerMessage(packetId++, PacketFuelCellSideConfig.class,
                PacketFuelCellSideConfig::encode, PacketFuelCellSideConfig::decode, PacketFuelCellSideConfig::handle);
        NETWORK.registerMessage(packetId++, PacketSyncFuelCellSideConfig.class,
                PacketSyncFuelCellSideConfig::encode, PacketSyncFuelCellSideConfig::decode, PacketSyncFuelCellSideConfig::handle);
        NETWORK.registerMessage(packetId++, PacketSyncFuelCellData.class,
                PacketSyncFuelCellData::encode, PacketSyncFuelCellData::decode, PacketSyncFuelCellData::handle);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, HydroConfig.SPEC);
    }

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                net.minecraft.client.gui.screens.MenuScreens.register(
                        MekMGMachines.OSMOTIC_GENERATOR_MENU.get(), OsmoticGeneratorScreen::new);
                net.minecraft.client.gui.screens.MenuScreens.register(
                        MekMGMachines.FUEL_CELL_GENERATOR_MENU.get(), FuelCellGeneratorScreen::new);
            });
        }
    }
}
