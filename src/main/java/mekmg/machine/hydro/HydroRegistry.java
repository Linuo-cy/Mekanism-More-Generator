package mekmg.machine.hydro;

import java.util.ArrayList;
import java.util.List;
import mekmg.item.RotorItem;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;

import static mekmg.item.MekMGItems.ITEMS;
import static mekmg.machine.MekMGMachines.BLOCKS;
import static mekmg.machine.MekMGMachines.BLOCK_ENTITIES;
import static mekmg.machine.MekMGMachines.MENUS;

/** Uses the existing deferred registers. No separate event bus or dependency on mekmm. */
public final class HydroRegistry {
    private static final List<DeferredHolder<Item, ? extends Item>> TAB = new ArrayList<>();
    public static final DeferredHolder<Block, HydroBlock> SMALL = machine(HydroTier.SMALL, false);
    public static final DeferredHolder<Block, HydroBlock> LARGE = machine(HydroTier.LARGE, false);
    public static final DeferredHolder<Block, HydroBlock> SHAFT = machine(HydroTier.SMALL, true);
    public static final DeferredHolder<Block, HydroBlock> LARGE_SHAFT = machine(HydroTier.LARGE, true);
    public static final DeferredHolder<Block, HydroBoundingBlock> BOUNDING =
            BLOCKS.register("hydro_bounding", HydroBoundingBlock::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HydroGeneratorBlockEntity>> GENERATOR_BE =
            BLOCK_ENTITIES.register("hydro_generator", () -> BlockEntityType.Builder.of(
                    HydroGeneratorBlockEntity::new, SMALL.get(), LARGE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DriveShaftBlockEntity>> SHAFT_BE =
            BLOCK_ENTITIES.register("drive_shaft", () -> BlockEntityType.Builder.of(
                    DriveShaftBlockEntity::new, SHAFT.get(), LARGE_SHAFT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HydroBoundingBlockEntity>> BOUNDING_BE =
            BLOCK_ENTITIES.register("hydro_bounding", () -> BlockEntityType.Builder.of(
                    HydroBoundingBlockEntity::new, BOUNDING.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<HydroGeneratorMenu>> MENU =
            MENUS.register("hydro_generator", () -> IMenuTypeExtension.create(HydroGeneratorMenu::new));

    public static final DeferredHolder<Block, Block> STORAGE = BLOCKS.register("block_reinforced_steel",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)));

    public static void registerItems() {
        for (var tier : HydroTier.values()) {
            for (var material : RotorMaterial.values()) {
                TAB.add(ITEMS.register(tier.prefix + material.id + "_rotor", () -> new RotorItem(tier, material)));
            }
        }
        TAB.add(ITEMS.register("dust_reinforced_steel", () -> new Item(new Item.Properties())));
        TAB.add(ITEMS.register("ingot_reinforced_steel", () -> new Item(new Item.Properties())));
        TAB.add(ITEMS.register("block_reinforced_steel", () -> new BlockItem(STORAGE.get(), new Item.Properties())));
    }

    private static DeferredHolder<Block, HydroBlock> machine(HydroTier tier, boolean shaft) {
        String name = tier.prefix + (shaft ? "drive_shaft" : "hydro_generator");
        var block = BLOCKS.register(name, () -> new HydroBlock(tier, shaft));
        TAB.add(ITEMS.register(name, () -> new HydroBlockItem(block.get())));
        return block;
    }

    public static List<DeferredHolder<Item, ? extends Item>> creativeItems() { return List.copyOf(TAB); }

    private HydroRegistry() {}
}
