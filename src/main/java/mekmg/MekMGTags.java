package mekmg;

import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Custom item and Mekanism chemical tags for MekMG.
 */
public final class MekMGTags {

    private MekMGTags() {
    }

    public static final class Chemicals {

        private Chemicals() {
        }

        /** Chemicals combustible in Mekanism's Gas-Burning Generator and accepted by the Fuel Cell Generator. */
        public static final TagKey<Chemical> COMBUSTIBLE_CHEMICALS = TagKey.create(
                MekanismAPI.CHEMICAL_REGISTRY_NAME,
                ResourceLocation.fromNamespaceAndPath("mek", "combustible_chemicals"));
    }

    public static final class Items {

        private Items() {
        }

        /** All ion exchange / semi-permeable membranes accepted by osmotic and fuel cell generators. */
        public static final TagKey<Item> MEMBRANES = ItemTags.create(
                ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "membranes"));

        /** Standard-tier membranes (1.0x osmotic, 1.2x fuel cell). */
        public static final TagKey<Item> NORMAL_MEMBRANES = ItemTags.create(
                ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "membranes/normal"));

        /** Advanced-tier membranes (configurable osmotic multiplier, 1.5x fuel cell). */
        public static final TagKey<Item> ADVANCED_MEMBRANES = ItemTags.create(
                ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "membranes/advanced"));
    }

    /** Returns true if the stack belongs to any membrane tag (allowing KubeJS additions to any of the three tags). */
    public static boolean isMembrane(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Items.MEMBRANES)
                || stack.is(Items.NORMAL_MEMBRANES)
                || stack.is(Items.ADVANCED_MEMBRANES));
    }

    /** Returns true if the stack is tagged as an advanced membrane. */
    public static boolean isAdvancedMembrane(ItemStack stack) {
        return !stack.isEmpty() && stack.is(Items.ADVANCED_MEMBRANES);
    }
}
