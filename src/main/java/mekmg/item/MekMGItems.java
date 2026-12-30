package mekmg.item;

import mekmg.MekMG;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Items added by this mod.
 */
public final class MekMGItems {

    private MekMGItems() {
    }

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, MekMG.MODID);

    public static final int NORMAL_MEMBRANE_DURABILITY = 1024;
    public static final int ADVANCED_MEMBRANE_DURABILITY = 4096;

    public static final DeferredHolder<Item, Item> ION_EXCHANGE_MEMBRANE = ITEMS.register("ion_exchange_membrane",
            () -> new MembraneItem(new Item.Properties().durability(NORMAL_MEMBRANE_DURABILITY)));

    public static final DeferredHolder<Item, Item> ADVANCED_ION_EXCHANGE_MEMBRANE = ITEMS.register("advanced_ion_exchange_membrane",
            () -> new MembraneItem(new Item.Properties().durability(ADVANCED_MEMBRANE_DURABILITY)));
}
