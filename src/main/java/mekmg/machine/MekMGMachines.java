package mekmg.machine;

import mekmg.MekMG;
import mekmg.item.MekMGItems;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Blocks, block entities and menus added by this mod.
 */
public final class MekMGMachines {

    private MekMGMachines() {
    }

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MekMG.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MekMG.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, MekMG.MODID);

    public static final RegistryObject<Block> OSMOTIC_GENERATOR = BLOCKS.register("osmotic_generator",
            () -> new OsmoticGeneratorBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK), OsmoticGeneratorTier.NORMAL));
    public static final RegistryObject<Block> LARGE_OSMOTIC_GENERATOR = BLOCKS.register("large_osmotic_generator",
            () -> new OsmoticGeneratorBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK), OsmoticGeneratorTier.LARGE));
    public static final RegistryObject<Block> OSMOTIC_BOUNDING = BLOCKS.register("osmotic_bounding",
            OsmoticBoundingBlock::new);
    public static final RegistryObject<Block> FUEL_CELL_GENERATOR = BLOCKS.register("fuel_cell_generator",
            () -> new FuelCellGeneratorBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));

    static {
        MekMGItems.ITEMS.register("osmotic_generator",
                () -> new BlockItem(OSMOTIC_GENERATOR.get(), new Item.Properties()));
        MekMGItems.ITEMS.register("large_osmotic_generator",
                () -> new BlockItem(LARGE_OSMOTIC_GENERATOR.get(), new Item.Properties()));
        MekMGItems.ITEMS.register("fuel_cell_generator",
                () -> new BlockItem(FUEL_CELL_GENERATOR.get(), new Item.Properties()));
    }

    public static final RegistryObject<BlockEntityType<OsmoticGeneratorBlockEntity>> OSMOTIC_GENERATOR_BE =
            BLOCK_ENTITIES.register("osmotic_generator",
                    () -> BlockEntityType.Builder.of(OsmoticGeneratorBlockEntity::new,
                            OSMOTIC_GENERATOR.get(), LARGE_OSMOTIC_GENERATOR.get()).build(null));

    public static final RegistryObject<BlockEntityType<BoundingBlockEntity>> OSMOTIC_BOUNDING_BE =
            BLOCK_ENTITIES.register("osmotic_bounding",
                    () -> BlockEntityType.Builder.of(BoundingBlockEntity::new,
                            OSMOTIC_BOUNDING.get()).build(null));

    public static final RegistryObject<BlockEntityType<FuelCellGeneratorBlockEntity>> FUEL_CELL_GENERATOR_BE =
            BLOCK_ENTITIES.register("fuel_cell_generator",
                    () -> BlockEntityType.Builder.of(FuelCellGeneratorBlockEntity::new,
                            FUEL_CELL_GENERATOR.get()).build(null));

    public static final RegistryObject<MenuType<OsmoticGeneratorMenu>> OSMOTIC_GENERATOR_MENU =
            MENUS.register("osmotic_generator",
                    () -> IForgeMenuType.create(OsmoticGeneratorMenu::new));

    public static final RegistryObject<MenuType<FuelCellGeneratorMenu>> FUEL_CELL_GENERATOR_MENU =
            MENUS.register("fuel_cell_generator",
                    () -> IForgeMenuType.create(FuelCellGeneratorMenu::new));
}
