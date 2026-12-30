package mekmg;

import mekmg.item.MekMGItems;
import mekmg.machine.MekMGMachines;
import mekmg.machine.hydro.HydroRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Creative tab for the mod.
 */
public final class MekMGTabs {

    private MekMGTabs() {
    }

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MekMG.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MEKMG_TAB = CREATIVE_TABS.register("mekmg",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.mekmg"))
                    .icon(() -> new ItemStack(MekMGItems.ADVANCED_ION_EXCHANGE_MEMBRANE.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(MekMGItems.ION_EXCHANGE_MEMBRANE.get());
                        output.accept(MekMGItems.ADVANCED_ION_EXCHANGE_MEMBRANE.get());
                        output.accept(MekMGMachines.OSMOTIC_GENERATOR.get());
                        output.accept(MekMGMachines.LARGE_OSMOTIC_GENERATOR.get());
                        output.accept(MekMGMachines.FUEL_CELL_GENERATOR.get());
                        HydroRegistry.creativeItems().forEach(item -> output.accept(item.get()));
                    })
                    .build());
}
