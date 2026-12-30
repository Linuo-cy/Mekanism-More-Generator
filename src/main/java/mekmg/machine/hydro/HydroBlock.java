package mekmg.machine.hydro;

import java.util.List;
import mekmg.machine.LargeMachineShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;

public final class HydroBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public final HydroTier tier;
    public final boolean shaft;

    HydroBlock(HydroTier tier, boolean shaft) {
        super(properties(shaft));
        this.tier = tier;
        this.shaft = shaft;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false));
    }

    private static Properties properties(boolean shaft) {
        var props = Properties.ofFullCopy(Blocks.IRON_BLOCK).dynamicShape().noOcclusion().pushReaction(PushReaction.BLOCK);
        // Dynamic shapes have no static solidity cache. Only shafts accept water.
        return shaft ? props : props.forceSolidOn();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED);
    }

    static HydroGeneratorBlockEntity bearing(Level level, BlockPos axis, Direction front, HydroTier tier) {
        if (!front.getAxis().isHorizontal()) return null;
        BlockPos base = axis.relative(front.getOpposite(), tier.radius).below(tier.radius - 1);
        if (!level.isLoaded(base) || !(level.getBlockEntity(base) instanceof HydroGeneratorBlockEntity g)
                || g.tier != tier || g.front() != front || !g.shaftPos().equals(axis)) return null;
        if (tier == HydroTier.LARGE) {
            BlockPos face = axis.relative(front.getOpposite());
            if (!level.isLoaded(face) || !(level.getBlockEntity(face) instanceof HydroBoundingBlockEntity part)
                    || !part.matches(g)) return null;
        }
        return g;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (shaft) {
            Direction dir = context.getClickedFace();
            var g = bearing(level, pos, dir, tier);
            if (g == null || player == null || !level.mayInteract(player, g.getBlockPos()) || level.getBlockState(pos).hasBlockEntity()
                    || (level instanceof ServerLevel server && g.structure(server) != null)) return null;
            var fluid = level.getFluidState(pos);
            return defaultBlockState().setValue(FACING, dir).setValue(WATERLOGGED, fluid.is(Fluids.WATER) && fluid.isSource());
        }
        if (tier == HydroTier.LARGE) {
            for (BlockPos offset : HydroTier.SHELL) {
                var p = pos.offset(offset);
                if (!level.isInWorldBounds(p) || !level.getWorldBorder().isWithinBounds(p) || !level.isLoaded(p)
                        || !level.getBlockState(p).canBeReplaced() || level.getBlockState(p).hasBlockEntity()
                        || !level.isUnobstructed(null, LargeMachineShapes.HYDRO.at(context.getHorizontalDirection().getOpposite(), offset)
                                .move(p.getX(), p.getY(), p.getZ()))
                        || player != null && (!level.mayInteract(player, p)
                        || !player.mayUseItemAt(p, context.getClickedFace(), context.getItemInHand()))) return null;
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return shaft || tier == HydroTier.LARGE ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (!shaft) return tier == HydroTier.LARGE ? LargeMachineShapes.HYDRO.at(state.getValue(FACING), BlockPos.ZERO) : Shapes.block();
        int i = tier == HydroTier.SMALL ? 5 : 3;
        return state.getValue(FACING).getAxis() == Direction.Axis.X ? box(0, i, i, 16, 16 - i, 16 - i) : box(i, i, 0, 16 - i, 16 - i, 16);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return getShape(state, level, pos, ctx);
    }

    @Override
    public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return shaft && SimpleWaterloggedBlock.super.canPlaceLiquid(player, level, pos, state, fluid);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbor) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, dir, other, level, pos, neighbor);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (shaft && level.getBlockEntity(pos) instanceof DriveShaftBlockEntity s) s.rescan();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return shaft ? new DriveShaftBlockEntity(pos, state) : new HydroGeneratorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (shaft && level.isClientSide) return (l, p, s, be) -> {
            var axis = (DriveShaftBlockEntity) be;
            axis.previousAngle = axis.angle;
            if (axis.speed() < 0 || axis.visual() < 0) axis.velocity = 0;
            else axis.velocity += (axis.speed() * (tier == HydroTier.SMALL ? 0.06F : 0.03F) - axis.velocity) * 0.13F;
            axis.angle += axis.velocity;
            if (axis.angle >= 360) { axis.angle -= 360; axis.previousAngle -= 360; }
        };
        if (!shaft && !level.isClientSide) return (l, p, s, be) -> ((HydroGeneratorBlockEntity) be).tick((ServerLevel) l);
        return null;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof DriveShaftBlockEntity s) s.verify(level);
    }

    static ItemInteractionResult interactItem(Level level, BlockPos pos, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (held.getItem() instanceof BlockItem b && b.getBlock() instanceof HydroBlock h && h.shaft) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        InteractionResult result = interact(level, pos, player, hand);
        return switch (result) {
            case PASS -> ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            case FAIL -> ItemInteractionResult.FAIL;
            case CONSUME, CONSUME_PARTIAL -> ItemInteractionResult.CONSUME;
            default -> ItemInteractionResult.sidedSuccess(level.isClientSide);
        };
    }

    static InteractionResult interact(Level level, BlockPos pos, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof BlockItem b && b.getBlock() instanceof HydroBlock h && h.shaft) return InteractionResult.PASS;
        boolean wrench = player.isShiftKeyDown() && !held.isEmpty()
                && "mekanism:configurator".equals(String.valueOf(BuiltInRegistries.ITEM.getKey(held.getItem())))
                && held.doesSneakBypassUse(level, pos, player);
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (!server.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (wrench) {
            if (!player.mayUseItemAt(pos, Direction.UP, held)) return InteractionResult.FAIL;
            server.destroyBlock(pos, !player.isCreative(), player);
        } else if (server.getBlockEntity(pos) instanceof DriveShaftBlockEntity s) {
            return s.use(server, player, hand);
        } else if (server.getBlockEntity(pos) instanceof HydroGeneratorBlockEntity g && player instanceof ServerPlayer sp) {
            sp.openMenu(g, pos);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return interactItem(level, pos, player, hand);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return interact(level, pos, player, InteractionHand.MAIN_HAND);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server) {
            if (level.getBlockEntity(pos) instanceof DriveShaftBlockEntity s) {
                ItemStack stack = s.detach(server);
                if (!stack.isEmpty()) popResource(server, pos, stack);
            } else if (level.getBlockEntity(pos) instanceof HydroGeneratorBlockEntity g) g.dismantle(server);
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(shaft ? "hydro.mekmg.shaft_hint" : "hydro.mekmg.machine_hint"));
    }
}
