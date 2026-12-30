package mekmg.machine.hydro;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Keep vanilla placement, inventory consumption, permissions and NeoForge multi-place snapshots together. */
final class HydroBlockItem extends BlockItem {
    HydroBlockItem(HydroBlock block) { super(block, new Properties()); }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        BlockState old = level.getBlockState(pos);
        if (!super.placeBlock(context, state)) return false;
        if (level.isClientSide) return true;
        var block = (HydroBlock) getBlock();
        if (block.shaft) {
            var g = HydroBlock.bearing(level, pos, state.getValue(HydroBlock.FACING), block.tier);
            if (g != null && level.getBlockEntity(pos) instanceof DriveShaftBlockEntity shaft) {
                shaft.connect(g);
                return true;
            }
        } else if (block.tier == HydroTier.SMALL || buildShell(level, pos)) return true;
        level.setBlock(pos, old, Block.UPDATE_ALL);
        return false;
    }

    static boolean placePart(Level level, HydroGeneratorBlockEntity g, BlockPos p) {
        var state = HydroRegistry.BOUNDING.get().defaultBlockState().setValue(HydroBlock.FACING, g.front())
                .setValue(HydroBoundingBlock.CENTER, p.equals(g.getBlockPos().above()));
        var old = level.getBlockState(p);
        if (!level.setBlock(p, state, Block.UPDATE_CLIENTS)) return false;
        if (!(level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part)) {
            if (level.getBlockState(p) == state) level.setBlock(p, old, Block.UPDATE_ALL);
            return false;
        }
        part.connect(g);
        return true;
    }

    static boolean buildShell(Level level, BlockPos base) {
        if (!(level.getBlockEntity(base) instanceof HydroGeneratorBlockEntity g) || g.tier != HydroTier.LARGE) return false;
        Map<BlockPos, BlockState> written = new LinkedHashMap<>();
        for (BlockPos offset : HydroTier.SHELL) {
            BlockPos p = base.offset(offset);
            if (!level.isLoaded(p)) break;
            var old = level.getBlockState(p);
            if (!old.canBeReplaced() || old.hasBlockEntity() || !placePart(level, g, p)) break;
            written.put(p, old);
        }
        if (written.size() == HydroTier.SHELL.size() && g.structure((net.minecraft.server.level.ServerLevel) level) == null) {
            return true;
        }
        written.forEach((p, old) -> {
            if (level.getBlockEntity(p) instanceof HydroBoundingBlockEntity part && (part.base == null || part.matches(g))) {
                part.unlink();
                level.setBlock(p, old, Block.UPDATE_ALL);
            }
        });
        return false;
    }
}
