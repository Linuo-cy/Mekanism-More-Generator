package mekmg.item;

import mekmg.MekMG;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Items added by this mod.
 */
public final class MekMGItems {

    private MekMGItems() {
    }

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MekMG.MODID);

    public static final int NORMAL_MEMBRANE_DURABILITY = 1024;
    public static final int ADVANCED_MEMBRANE_DURABILITY = 4096;

    public static final RegistryObject<Item> ION_EXCHANGE_MEMBRANE = ITEMS.register("ion_exchange_membrane",
            () -> new MembraneItem(new Item.Properties().durability(NORMAL_MEMBRANE_DURABILITY)));

    public static final RegistryObject<Item> ADVANCED_ION_EXCHANGE_MEMBRANE = ITEMS.register("advanced_ion_exchange_membrane",
            () -> new MembraneItem(new Item.Properties().durability(ADVANCED_MEMBRANE_DURABILITY)));
}
