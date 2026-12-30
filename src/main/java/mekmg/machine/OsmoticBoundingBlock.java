package mekmg.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Invisible collision block used by the large osmotic generator. Each cell of the machine's 3x3x2 footprint
 * holds one of these (except the main cell) so the whole machine is solid. Right clicks, selection outlines,
 * creative picks, mining speed, explosions, and two-stage breaks are forwarded to the main machine block.
 */
public class OsmoticBoundingBlock extends Block implements EntityBlock {

    private static final VoxelShape FULL = Shapes.block();

    public OsmoticBoundingBlock() {
        super(Properties.of()
                .mapColor(MapColor.NONE)
                .noOcclusion()
                .noLootTable()
                .strength(5.0F, 6.0F)
                .requiresCorrectToolForDrops()
                .dynamicShape()
                .forceSolidOn()
                .noParticlesOnBreak()
                .pushReaction(PushReaction.BLOCK)
                .isValidSpawn((state, level, pos, entity) -> false)
                .isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false)
                .isViewBlocking((state, level, pos) -> false));
    }

    @Nullable
    private static BlockPos getMainPos(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof BoundingBlockEntity be) {
            BlockPos mainPos = be.getMainPos();
            if (mainPos != null && !mainPos.equals(pos)) {
                return mainPos;
            }
        }
        return null;
    }

    private static boolean isLargeGenerator(BlockGetter level, BlockPos pos) {
        if (level instanceof Level lvl && (!lvl.isInWorldBounds(pos) || !lvl.isLoaded(pos))) {
            return false;
        }
        try {
            return level.getBlockState(pos).is(MekMGMachines.LARGE_OSMOTIC_GENERATOR.get());
        } catch (ArrayIndexOutOfBoundsException e) {
            return false;
        }
    }

    /**
     * Resolves the main large generator position, falling back to an immediate 3x3x3 neighbourhood scan
     * for client-side shape/pick queries before block entity sync arrives.
     */
    @Nullable
    private static BlockPos findMainBlock(BlockGetter level, BlockPos pos) {
        BlockPos main = getMainPos(level, pos);
        if (main != null && isLargeGenerator(level, main)) {
            return main;
        }
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (!p.equals(pos) && isLargeGenerator(level, p)) {
                return p.immutable();
            }
        }
        return null;
    }

    // Lighting runs off-thread. This cell is always solid and must not look up the controller's chunk.
    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return false;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        BlockPos base = getMainPos(level, pos);
        if (base == null || !isLargeGenerator(level, base)) return FULL;
        var facing = level.getBlockState(base).getValue(OsmoticGeneratorBlock.FACING);
        return LargeMachineShapes.OSMOTIC.at(facing, pos.subtract(base));
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockPos mainPos = findMainBlock(level, pos);
        if (mainPos == null) {
            return super.getDestroyProgress(state, player, level, pos);
        }
        return level.getBlockState(mainPos).getDestroyProgress(player, level, mainPos);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        BlockPos mainPos = getMainPos(level, pos);
        if (mainPos == null || !isLargeGenerator(level, mainPos)) {
            return super.getExplosionResistance(state, level, pos, explosion);
        }
        return level.getBlockState(mainPos).getExplosionResistance(level, mainPos, explosion);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BoundingBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos main = getMainPos(level, pos);
        if (main != null && isLargeGenerator(level, main)) {
            return level.getBlockState(main).use(level, player, hand, hit.withPosition(main));
        }
        return InteractionResult.PASS;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        BlockPos main = findMainBlock(level, pos);
        if (main != null) {
            return level.getBlockState(main).getCloneItemStack(target, level, main, player);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            BlockPos mainPos = getMainPos(level, pos);
            if (mainPos != null && isLargeGenerator(level, mainPos)) {
                level.removeBlock(mainPos, false);
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        if (willHarvest) {
            // Defer removal until playerDestroy so the main BlockEntity stays alive for copy_nbt loot drops.
            return true;
        }
        BlockPos mainPos = getMainPos(level, pos);
        if (mainPos != null && isLargeGenerator(level, mainPos)) {
            BlockState mainState = level.getBlockState(mainPos);
            mainState.onDestroyedByPlayer(level, mainPos, player, false, mainState.getFluidState());
        }
        return super.onDestroyedByPlayer(state, level, pos, player, false, fluid);
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
        BlockPos mainPos = blockEntity instanceof BoundingBlockEntity be ? be.getMainPos() : getMainPos(level, pos);
        if (mainPos != null && !mainPos.equals(pos) && isLargeGenerator(level, mainPos)) {
            BlockState mainState = level.getBlockState(mainPos);
            BlockEntity mainBe = level.getBlockEntity(mainPos);
            mainState.getBlock().playerDestroy(level, player, mainPos, mainState, mainBe, tool);
            level.removeBlock(mainPos, false);
        } else {
            super.playerDestroy(level, player, pos, state, blockEntity, tool);
        }
        if (level.getBlockState(pos).is(this)) {
            level.removeBlock(pos, false);
        }
    }

    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        BlockPos mainPos = getMainPos(level, pos);
        if (mainPos != null && isLargeGenerator(level, mainPos)) {
            BlockState mainState = level.getBlockState(mainPos);
            if (level instanceof ServerLevel serverLevel) {
                LootParams.Builder lootContextBuilder = new LootParams.Builder(serverLevel)
                        .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(mainPos))
                        .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                        .withOptionalParameter(LootContextParams.BLOCK_ENTITY, serverLevel.getBlockEntity(mainPos))
                        .withOptionalParameter(LootContextParams.THIS_ENTITY, explosion.getExploder());
                if (explosion.blockInteraction == Explosion.BlockInteraction.DESTROY_WITH_DECAY) {
                    lootContextBuilder.withParameter(LootContextParams.EXPLOSION_RADIUS, explosion.radius);
                }
                mainState.getDrops(lootContextBuilder).forEach(stack -> Block.popResource(serverLevel, mainPos, stack));
            }
            mainState.onBlockExploded(level, mainPos, explosion);
        }
        super.onBlockExploded(state, level, pos, explosion);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, 1);
        }
        super.onPlace(state, level, pos, oldState, movedByPiston);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean isMoving) {
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, 1);
        }
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, isMoving);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockPos main = getMainPos(level, pos);
        if (main == null) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            return;
        }
        if (level.isInWorldBounds(main) && !level.isLoaded(main)) {
            return; // Wait until the adjacent chunk containing the main block is loaded.
        }
        if (!isLargeGenerator(level, main)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }
}
