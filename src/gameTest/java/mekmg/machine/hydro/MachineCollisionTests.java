package mekmg.machine.hydro;

import mekmg.MekMG;
import mekmg.machine.MekMGMachines;
import mekmg.machine.OsmoticGeneratorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekMG.MODID)
@PrefixGameTestTemplate(false)
public class MachineCollisionTests {
    @GameTest(template = "hydro", timeoutTicks = 120)
    public static void waterCannotWashAwayMachines(GameTestHelper test) {
        checkFluid(test, Fluids.WATER);
    }

    @GameTest(template = "hydro", timeoutTicks = 120)
    public static void lavaCannotWashAwayMachines(GameTestHelper test) {
        checkFluid(test, Fluids.LAVA);
    }

    private static void checkFluid(GameTestHelper test, Fluid fluid) {
        var level = test.getLevel();
        var source = fluid.defaultFluidState().createLegacyBlock();
        var original = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.entity.BlockEntity>();
        for (boolean hydro : new boolean[]{false, true}) {
            var base = test.absolutePos(new BlockPos(hydro ? 9 : 3, 2, 6));
            level.setBlockAndUpdate(base, (hydro ? HydroRegistry.LARGE.get()
                    : MekMGMachines.LARGE_OSMOTIC_GENERATOR.get()).defaultBlockState());
            if (hydro) test.assertTrue(HydroBlockItem.buildShell(level, base), "Shell");
            int height = hydro ? 3 : 2;
            for (var p : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, height - 1, 1))) {
                test.assertTrue(level.getBlockState(p).blocksMotion(), "Fluid can replace " + p);
                original.put(p.immutable(), level.getBlockEntity(p));
            }
            // Downward flow hits the open corner. A supported source also flows against the side.
            level.setBlockAndUpdate(base.above(height).east().north(), source);
            level.setBlockAndUpdate(base.south(2).below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(base.south(2), source);
            level.setBlockAndUpdate(base.below(2), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(base.below(), source);
        }
        var control = test.absolutePos(new BlockPos(6, 6, 6));
        level.setBlockAndUpdate(control, source);
        test.runAfterDelay(70, () -> {
            test.assertTrue(level.getFluidState(control.below()).getType().isSame(fluid), "Control fluid did not flow");
            original.forEach((pos, be) -> test.assertTrue(be != null && level.getBlockEntity(pos) == be
                    && level.getFluidState(pos).isEmpty(), "Fluid replaced machine at " + pos));
            test.succeed();
        });
    }

    @GameTest(template = "hydro")
    public static void machineProfiles(GameTestHelper test) {
        var level = test.getLevel();
        for (boolean hydro : new boolean[]{false, true}) {
            var base = test.absolutePos(new BlockPos(hydro ? 9 : 3, 2, 6));
            double volume = 0;
            for (var dir : Direction.Plane.HORIZONTAL) {
                var state = hydro ? HydroRegistry.LARGE.get().defaultBlockState().setValue(HydroBlock.FACING, dir)
                        : MekMGMachines.LARGE_OSMOTIC_GENERATOR.get().defaultBlockState().setValue(OsmoticGeneratorBlock.FACING, dir);
                level.setBlockAndUpdate(base, state);
                if (hydro) test.assertTrue(HydroBlockItem.buildShell(level, base), "Shell");
                double sum = 0;
                for (var p : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, hydro ? 2 : 1, 1))) {
                    var block = level.getBlockState(p);
                    var shape = block.getCollisionShape(level, p);
                    test.assertTrue(shape == block.getShape(level, p), "Outline mismatch " + p);
                    for (AABB box : shape.toAabbs()) {
                        test.assertTrue(box.minX >= 0 && box.minY >= 0 && box.minZ >= 0 && box.maxX <= 1
                                && box.maxY <= 1 && box.maxZ <= 1, "Collision leaked into adjacent cell");
                        sum += box.getXsize() * box.getYsize() * box.getZsize();
                    }
                }
                test.assertTrue(sum > 1 && sum < (hydro ? 26 : 17), "Full cuboid or empty " + sum);
                if (volume > 0) test.assertTrue(Math.abs(sum - volume) < 0.0001, "Rotation changed volume");
                volume = sum;
                var corner = base.offset(1, hydro ? 2 : 1, 1);
                test.assertTrue(!level.getBlockState(corner).getCollisionShape(level, corner)
                        .toAabbs().stream().anyMatch(b -> b.intersects(new AABB(.96, .96, .96, 1, 1, 1))), "Invisible corner");
                test.assertTrue(!state.getCollisionShape(level, base).isEmpty(), "Missing base");
                level.removeBlock(base, false);
            }
        }
        test.succeed();
    }
}
