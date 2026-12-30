package mekmg.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

/**
 * Osmotic generator. The large tier occupies a centered 3x3x2 volume and uses invisible bounding blocks
 * for the corresponding portion of the model collision.
 */
public class OsmoticGeneratorBlock extends Block implements EntityBlock {

    /** Horizontal facing of the machine. The front faces the player when placed. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** Per-side visual port flags, driven by the side configuration (used by the small machine). */
    public static final BooleanProperty PORT_NORTH = BooleanProperty.create("port_north");
    public static final BooleanProperty PORT_SOUTH = BooleanProperty.create("port_south");
    public static final BooleanProperty PORT_EAST = BooleanProperty.create("port_east");
    public static final BooleanProperty PORT_WEST = BooleanProperty.create("port_west");
    public static final BooleanProperty PORT_UP = BooleanProperty.create("port_up");
    public static final BooleanProperty PORT_DOWN = BooleanProperty.create("port_down");

    /** Every cell the large generator occupies except its own cell. */
    private static final BlockPos[] LARGE_OFFSETS = new BlockPos[17];

    static {
        int i = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    LARGE_OFFSETS[i++] = new BlockPos(dx, dy, dz);
                }
            }
        }
    }

    private final OsmoticGeneratorTier tier;

    public OsmoticGeneratorBlock(Properties properties, OsmoticGeneratorTier tier) {
        super(tier == OsmoticGeneratorTier.LARGE ? properties.noOcclusion().dynamicShape().forceSolidOn() : properties);
        this.tier = tier;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(PORT_NORTH, false)
                .setValue(PORT_SOUTH, false)
                .setValue(PORT_EAST, false)
                .setValue(PORT_WEST, false)
                .setValue(PORT_UP, false)
                .setValue(PORT_DOWN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PORT_NORTH, PORT_SOUTH, PORT_EAST, PORT_WEST, PORT_UP, PORT_DOWN);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (tier == OsmoticGeneratorTier.LARGE) {
            BlockPos pos = context.getClickedPos();
            Level level = context.getLevel();
            // The machine occupies a 3x3x2 area standing on the placed block; require every cell to be in bounds and free.
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos target = pos.offset(dx, dy, dz);
                        if (!level.isInWorldBounds(target) || !level.isLoaded(target) || !level.getBlockState(target).canBeReplaced(context)
                                || !level.isUnobstructed(null, LargeMachineShapes.OSMOTIC
                                    .at(context.getHorizontalDirection().getOpposite(), target.subtract(pos))
                                    .move(target.getX(),target.getY(),target.getZ()))) {
                            return null;
                        }
                    }
                }
            }
        }
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (tier == OsmoticGeneratorTier.LARGE && !level.isClientSide) {
            placeBoundingBlocks(level, pos, getBoundingOffsets());
        }
        super.onPlace(state, level, pos, oldState, movedByPiston);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (tier == OsmoticGeneratorTier.LARGE && !level.isClientSide && !state.is(newState.getBlock())) {
            removeBoundingBlocks(level, pos, getBoundingOffsets());
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    /**
     * Places invisible collision blocks in every free cell of the machine's 3x3x2 footprint. Idempotent and
     * self-healing: existing bounding blocks are re-linked to the main block and neighbours are notified so
     * connected pipes/cables re-query their capabilities. Returns true once every cell is present and linked.
     */
    public static boolean placeBoundingBlocks(Level level, BlockPos mainPos) {
        return placeBoundingBlocks(level, mainPos, LARGE_OFFSETS);
    }

    /**
     * Places invisible collision blocks in the given cells (the machine's footprint).
     */
    public static boolean placeBoundingBlocks(Level level, BlockPos mainPos, BlockPos[] offsets) {
        boolean complete = true;
        for (BlockPos offset : offsets) {
            BlockPos target = mainPos.offset(offset);
            if (!level.isInWorldBounds(target) || !level.isLoaded(target)) {
                complete = false; // e.g. cell in an adjacent chunk that is not loaded yet - retry later
                continue;
            }
            BlockState existing = level.getBlockState(target);
            if (existing.is(MekMGMachines.OSMOTIC_BOUNDING.get())) {
                if (level.getBlockEntity(target) instanceof BoundingBlockEntity be) {
                    if (be.getMainPos() == null) {
                        be.setMainPos(mainPos);
                        notifyNeighborsOfChange(level, target);
                    } else if (!mainPos.equals(be.getMainPos())) {
                        complete = false; // Never claim another generator's bounding block.
                    }
                } else {
                    complete = false; // block entity not ready yet - retry later
                }
                continue;
            }
            if (!existing.canBeReplaced()) {
                complete = false;
                continue; // e.g. solid block occupying this cell - do not overwrite it
            }
            level.setBlock(target, MekMGMachines.OSMOTIC_BOUNDING.get().defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(target) instanceof BoundingBlockEntity be) {
                be.setMainPos(mainPos);
                notifyNeighborsOfChange(level, target);
            } else {
                complete = false; // block entity not available right after placement - retry later
            }
        }
        return complete;
    }

    private static void removeBoundingBlocks(Level level, BlockPos mainPos, BlockPos[] offsets) {
        for (BlockPos offset : offsets) {
            BlockPos target = mainPos.offset(offset);
            if (level.isInWorldBounds(target) && level.isLoaded(target)
                    && level.getBlockState(target).is(MekMGMachines.OSMOTIC_BOUNDING.get())
                    && level.getBlockEntity(target) instanceof BoundingBlockEntity be
                    && mainPos.equals(be.getMainPos())) {
                level.removeBlock(target, false);
            }
        }
    }

    /**
     * Notifies the neighbor in the given direction using both Forge's {@code onNeighborChange} and vanilla's
     * {@code neighborChanged} so cables, pipes, and comparators immediately re-query capabilities.
     */
    public static void notifyNeighborOfChange(Level level, BlockPos fromPos, Direction side) {
        BlockPos neighborPos = fromPos.relative(side);
        if (level.isInWorldBounds(neighborPos) && level.isLoaded(neighborPos)) {
            BlockState neighborState = level.getBlockState(neighborPos);
            Block sourceBlock = level.getBlockState(fromPos).getBlock();
            neighborState.onNeighborChange(level, neighborPos, fromPos);
            level.neighborChanged(neighborPos, sourceBlock, fromPos);
        }
    }

    public static void notifyNeighborsOfChange(Level level, BlockPos fromPos) {
        for (Direction side : Direction.values()) {
            notifyNeighborOfChange(level, fromPos, side);
        }
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OsmoticGeneratorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide && type == MekMGMachines.OSMOTIC_GENERATOR_BE.get()
                ? (lvl, pos, st, be) -> OsmoticGeneratorBlockEntity.serverTick(lvl, pos, st, (OsmoticGeneratorBlockEntity) be)
                : null;
    }

    @Nullable
    @Override
    public MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof MenuProvider provider ? provider : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            MenuProvider provider = state.getMenuProvider(level, pos);
            if (provider != null && player instanceof ServerPlayer serverPlayer) {
                NetworkHooks.openScreen(serverPlayer, provider, buf -> buf.writeBlockPos(pos));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return tier == OsmoticGeneratorTier.LARGE ? LargeMachineShapes.OSMOTIC.at(state.getValue(FACING), BlockPos.ZERO) : super.getShape(state, level, pos, context);
    }

    /**
     * Cell offsets (relative to the placed block) that get an invisible bounding
     * block. Subclasses of the LARGE tier may override this to add extra cells
     * without affecting the base large generator.
     */
    protected BlockPos[] getBoundingOffsets() {
        return LARGE_OFFSETS;
    }
}
