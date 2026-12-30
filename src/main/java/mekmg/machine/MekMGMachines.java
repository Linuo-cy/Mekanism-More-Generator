package mekmg.machine;

import mekmg.MekMG;
import mekmg.item.MekMGItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Blocks, block entities and menus added by this mod.
 */
public final class MekMGMachines {

    private MekMGMachines() {
    }

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MekMG.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MekMG.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MekMG.MODID);

    public static final DeferredHolder<Block, Block> OSMOTIC_GENERATOR = BLOCKS.register("osmotic_generator",
            () -> new OsmoticGeneratorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), OsmoticGeneratorTier.NORMAL));
    public static final DeferredHolder<Block, Block> LARGE_OSMOTIC_GENERATOR = BLOCKS.register("large_osmotic_generator",
            () -> new OsmoticGeneratorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), OsmoticGeneratorTier.LARGE));
    public static final DeferredHolder<Block, Block> OSMOTIC_BOUNDING = BLOCKS.register("osmotic_bounding",
            OsmoticBoundingBlock::new);
    public static final DeferredHolder<Block, Block> FUEL_CELL_GENERATOR = BLOCKS.register("fuel_cell_generator",
            () -> new FuelCellGeneratorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)));

    static {
        MekMGItems.ITEMS.register("osmotic_generator",
                () -> new BlockItem(OSMOTIC_GENERATOR.get(), new Item.Properties()));
        MekMGItems.ITEMS.register("large_osmotic_generator",
                () -> new BlockItem(LARGE_OSMOTIC_GENERATOR.get(), new Item.Properties()));
        MekMGItems.ITEMS.register("fuel_cell_generator",
                () -> new BlockItem(FUEL_CELL_GENERATOR.get(), new Item.Properties()));
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OsmoticGeneratorBlockEntity>> OSMOTIC_GENERATOR_BE =
            BLOCK_ENTITIES.register("osmotic_generator",
                    () -> BlockEntityType.Builder.of(OsmoticGeneratorBlockEntity::new,
                            OSMOTIC_GENERATOR.get(), LARGE_OSMOTIC_GENERATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BoundingBlockEntity>> OSMOTIC_BOUNDING_BE =
            BLOCK_ENTITIES.register("osmotic_bounding",
                    () -> BlockEntityType.Builder.of(BoundingBlockEntity::new,
                            OSMOTIC_BOUNDING.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FuelCellGeneratorBlockEntity>> FUEL_CELL_GENERATOR_BE =
            BLOCK_ENTITIES.register("fuel_cell_generator",
                    () -> BlockEntityType.Builder.of(FuelCellGeneratorBlockEntity::new,
                            FUEL_CELL_GENERATOR.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<OsmoticGeneratorMenu>> OSMOTIC_GENERATOR_MENU =
            MENUS.register("osmotic_generator",
                    () -> IMenuTypeExtension.create(OsmoticGeneratorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<FuelCellGeneratorMenu>> FUEL_CELL_GENERATOR_MENU =
            MENUS.register("fuel_cell_generator",
                    () -> IMenuTypeExtension.create(FuelCellGeneratorMenu::new));
}
