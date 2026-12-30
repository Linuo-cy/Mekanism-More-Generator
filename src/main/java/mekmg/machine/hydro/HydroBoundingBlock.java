package mekmg.machine.hydro;

import mekmg.machine.LargeMachineShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class HydroBoundingBlock extends Block implements EntityBlock {
    static final BooleanProperty CENTER = BooleanProperty.create("center");

    HydroBoundingBlock() {
        super(Properties.ofFullCopy(Blocks.IRON_BLOCK).dynamicShape().forceSolidOn()
                .noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(CENTER, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CENTER, HydroBlock.FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(CENTER) ? RenderShape.MODEL : RenderShape.INVISIBLE;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return false;
    }

    @Override
    public HydroBoundingBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HydroBoundingBlockEntity(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof HydroBoundingBlockEntity part && part.base != null) {
            return LargeMachineShapes.HYDRO.at(state.getValue(HydroBlock.FACING), pos.subtract(part.base));
        }
        return Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return getShape(s, l, p, c);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState s, HitResult hit, LevelReader level, BlockPos p, Player player) {
        return new ItemStack(HydroRegistry.LARGE.get());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part && part.machine() != null) {
            return HydroBlock.interactItem(level, part.base, player, hand);
        }
        return ItemInteractionResult.FAIL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part && part.machine() != null) {
            return HydroBlock.interact(level, part.base, player, InteractionHand.MAIN_HAND);
        }
        return InteractionResult.FAIL;
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos p, Player player,
                                       boolean harvest, FluidState fluid) {
        if (level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part) {
            if (part.base != null && !level.mayInteract(player, part.base)) return false;
            part.drop = harvest && !player.isCreative();
        }
        return super.onDestroyedByPlayer(state, level, p, player, harvest, fluid);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos p, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server
                && level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part) part.broken(server);
        super.onRemove(state, level, p, next, moving);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos p, RandomSource random) {
        if (level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part) part.verify(level);
    }
}
