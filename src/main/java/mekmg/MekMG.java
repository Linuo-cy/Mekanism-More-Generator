package mekmg;

import mekmg.chem.MekChemicals;
import mekmg.fluid.MekFluidType;
import mekmg.fluid.MekFluids;
import mekmg.item.MekMGItems;
import mekmg.machine.FuelCellGeneratorBlockEntity;
import mekmg.machine.FuelCellGeneratorScreen;
import mekmg.machine.MekMGMachines;
import mekmg.machine.OsmoticGeneratorScreen;
import mekmg.machine.hydro.HydroConfig;
import mekmg.machine.hydro.HydroRegistry;
import mekmg.network.PacketFuelCellSideConfig;
import mekmg.network.PacketHydro;
import mekmg.network.PacketSideConfig;
import mekmg.network.PacketSyncFuelCellData;
import mekmg.network.PacketSyncFuelCellSideConfig;
import mekmg.network.PacketSyncMachineData;
import mekmg.network.PacketSyncSideConfig;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(MekMG.MODID)
public class MekMG {

    public static final String MODID = "mekmg";
    private static final String PROTOCOL_VERSION = "4";

    public MekMG(IEventBus modEventBus, ModContainer modContainer) {
        // Register data components
        MekMGDataComponents.DATA_COMPONENTS.register(modEventBus);
        // Register machines (blocks, block entities, menus)
        HydroRegistry.registerItems();
        MekMGMachines.BLOCKS.register(modEventBus);
        MekMGMachines.BLOCK_ENTITIES.register(modEventBus);
        MekMGMachines.MENUS.register(modEventBus);
        // Register items
        MekMGItems.ITEMS.register(modEventBus);
        // Register creative tab
        MekMGTabs.CREATIVE_TABS.register(modEventBus);
        // Register Mekanism chemicals
        MekChemicals.CHEMICALS.register(modEventBus);
        // Register fluid types and fluids
        MekFluids.FLUID_TYPES.register(modEventBus);
        MekFluids.FLUIDS.register(modEventBus);

        modEventBus.addListener(MekMG::registerPayloads);
        modEventBus.addListener(MekMG::registerCapabilities);

        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modContainer.registerConfig(ModConfig.Type.SERVER, HydroConfig.SPEC);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(PacketSideConfig.TYPE, PacketSideConfig.STREAM_CODEC, PacketSideConfig::handle);
        registrar.playToClient(PacketSyncSideConfig.TYPE, PacketSyncSideConfig.STREAM_CODEC, PacketSyncSideConfig::handle);
        registrar.playToClient(PacketSyncMachineData.TYPE, PacketSyncMachineData.STREAM_CODEC, PacketSyncMachineData::handle);
        registrar.playToClient(PacketHydro.TYPE, PacketHydro.STREAM_CODEC, PacketHydro::handle);
        registrar.playToServer(PacketFuelCellSideConfig.TYPE, PacketFuelCellSideConfig.STREAM_CODEC, PacketFuelCellSideConfig::handle);
        registrar.playToClient(PacketSyncFuelCellSideConfig.TYPE, PacketSyncFuelCellSideConfig.STREAM_CODEC, PacketSyncFuelCellSideConfig::handle);
        registrar.playToClient(PacketSyncFuelCellData.TYPE, PacketSyncFuelCellData.STREAM_CODEC, PacketSyncFuelCellData::handle);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, MekMGMachines.OSMOTIC_GENERATOR_BE.get(),
                (be, side) -> be.getEnergyCapability(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MekMGMachines.OSMOTIC_GENERATOR_BE.get(),
                (be, side) -> be.getFluidCapability(side));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MekMGMachines.OSMOTIC_GENERATOR_BE.get(),
                (be, side) -> be.getItemCapability(side));

        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, MekMGMachines.OSMOTIC_BOUNDING_BE.get(),
                (be, side) -> be.getEnergyCapability(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MekMGMachines.OSMOTIC_BOUNDING_BE.get(),
                (be, side) -> be.getFluidCapability(side));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MekMGMachines.OSMOTIC_BOUNDING_BE.get(),
                (be, side) -> be.getItemCapability(side));

        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, MekMGMachines.FUEL_CELL_GENERATOR_BE.get(),
                (be, side) -> be.getEnergyCapability(side));
        event.registerBlockEntity(FuelCellGeneratorBlockEntity.CHEMICAL_CAP, MekMGMachines.FUEL_CELL_GENERATOR_BE.get(),
                (be, side) -> be.getChemicalCapability(side));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MekMGMachines.FUEL_CELL_GENERATOR_BE.get(),
                (be, side) -> be.getItemCapability(side));

        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HydroRegistry.GENERATOR_BE.get(),
                (be, side) -> be.getEnergyCapability(side));
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HydroRegistry.BOUNDING_BE.get(),
                (be, side) -> be.getEnergyCapability(side));
    }

    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static class ClientModEvents {

        @SubscribeEvent
        public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
            event.register(MekMGMachines.OSMOTIC_GENERATOR_MENU.get(), OsmoticGeneratorScreen::new);
            event.register(MekMGMachines.FUEL_CELL_GENERATOR_MENU.get(), FuelCellGeneratorScreen::new);
        }

        @SubscribeEvent
        public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
            registerFluidExtension(event, (MekFluidType) MekFluids.LIQUID_BENZENE_TYPE.get());
            registerFluidExtension(event, (MekFluidType) MekFluids.LIQUID_STYRENE_TYPE.get());
            registerFluidExtension(event, (MekFluidType) MekFluids.LIQUID_POLYSTYRENE_TYPE.get());
        }

        private static void registerFluidExtension(RegisterClientExtensionsEvent event, MekFluidType fluidType) {
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override
                public ResourceLocation getStillTexture() {
                    return fluidType.getStillTexture();
                }

                @Override
                public ResourceLocation getFlowingTexture() {
                    return fluidType.getFlowingTexture();
                }
            }, fluidType);
        }
    }
}
