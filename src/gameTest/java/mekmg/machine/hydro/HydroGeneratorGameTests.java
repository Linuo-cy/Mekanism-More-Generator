package mekmg.machine.hydro;

import java.util.HashSet;
import mekmg.MekMG;
import mekmg.item.RotorItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekMG.MODID)
@PrefixGameTestTemplate(false)
public final class HydroGeneratorGameTests {
    private static final BlockPos P = new BlockPos(6, 3, 6);

    private static ItemStack rotor(HydroTier tier, RotorMaterial m) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                MekMG.MODID, tier.prefix + m.id + "_rotor")));
    }

    private static HydroGeneratorBlockEntity place(GameTestHelper test, BlockPos p, HydroTier tier, Direction front) {
        var server = test.getLevel();
        var base = test.absolutePos(p);
        boolean large = tier == HydroTier.LARGE;
        server.setBlockAndUpdate(base, (large ? HydroRegistry.LARGE : HydroRegistry.SMALL).get()
                .defaultBlockState().setValue(HydroBlock.FACING, front));
        if (large) test.assertTrue(HydroBlockItem.buildShell(server, base), "Shell failed");
        var g = (HydroGeneratorBlockEntity) server.getBlockEntity(base);
        server.setBlockAndUpdate(g.shaftPos(), (large ? HydroRegistry.LARGE_SHAFT : HydroRegistry.SHAFT).get()
                .defaultBlockState().setValue(HydroBlock.FACING, front));
        ((DriveShaftBlockEntity) server.getBlockEntity(g.shaftPos())).connect(g);
        test.assertTrue(g.shaft() != null, "Missing shaft");
        return g;
    }

    private static void fill(ServerLevel level, DriveShaftBlockEntity s) {
        for (var p : s.occupiedPlane()) if (!p.equals(s.getBlockPos())) {
            level.setBlock(p, Fluids.WATER.getFlowing(7, true).createLegacyBlock(), 2);
        }
        s.rescan();
    }

    @GameTest(template = "hydro")
    public static void shaftWaterlogging(GameTestHelper test) {
        var level = test.getLevel();
        for (var tier : HydroTier.values()) {
            var g = place(test, tier == HydroTier.SMALL ? P.west(3) : P.east(3), tier, Direction.NORTH);
            var shaft = g.shaft();
            var pos = g.shaftPos();
            var state = level.getBlockState(pos);
            var block = (HydroBlock) state.getBlock();
            test.assertTrue(block.canPlaceLiquid(null, level, pos, state, Fluids.WATER)
                    && !block.canPlaceLiquid(null, level, pos, state, Fluids.LAVA), "Shaft liquid types");
            test.assertTrue(block.placeLiquid(level, pos, state, Fluids.WATER.getSource(false))
                    && level.getFluidState(pos).isSource() && g.shaft() == shaft, "Waterlogging broke link");
            test.assertTrue(!block.pickupBlock(null, level, pos, level.getBlockState(pos)).isEmpty()
                    && level.getFluidState(pos).isEmpty() && g.shaft() == shaft, "Draining broke link");
        }
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void lifetimeAndLayout(GameTestHelper test) {
        int[][] expected = {{589, 926, 1263, 1600}, {736842, 1157895, 1578947, 2000000}};
        for (var tier : HydroTier.values()) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                var axis = tier.axis(P, dir);
                var plane = tier.plane(axis, dir);
                test.assertTrue(new HashSet<>(plane).size() == tier.cells + 1 && plane.contains(axis)
                        && plane.contains(axis.below(tier.radius)) && axis.getY() - tier.radius == P.getY() - 1
                        && tier.port(P, dir).relative(dir.getOpposite()).equals(tier.axis(P, dir.getOpposite())), "Geometry");
            }
            for (var material : RotorMaterial.values()) {
                int left = material.life();
                long carry = 0, wear = 0, total = 0;
                for (int t = 0; t < material.life() * 20; t++) {
                    if (left <= 0) test.fail("Premature expiry");
                    var step = HydroMath.step(tier.power(), material.efficiency(), 95, 1000, 1000, Integer.MAX_VALUE, left, carry, wear);
                    if (t == 0) test.assertTrue(step.display() == expected[tier.ordinal()][material.ordinal()], "Rated power");
                    left -= step.used();
                    carry = step.carry();
                    wear = step.wear();
                    total += step.energy();
                }
                test.assertTrue(left == 0 && total == (long) tier.power() * material.efficiency() * material.life() * 20 / 95, "Lifetime");
            }
        }
        var last = HydroMath.step(1600, 95, 95, 1000, 1000, 1600, 1, 0, 31999L * 95);
        test.assertTrue(last.used() == 1 && last.energy() == 1, "Final FE");
        var partial = HydroMath.step(1600, 95, 95, 1000, 1000, 1, 2, 0, 0);
        test.assertTrue(partial.wear() == 95 && partial.energy() == 1 && partial.carry() == 0, "Space limit");
        var extreme = HydroMath.step(Integer.MAX_VALUE / 2, 100, 100, 240000, 240000, Integer.MAX_VALUE, 1, 0, 0);
        test.assertTrue(extreme.energy() == Integer.MAX_VALUE / 2, "Overflow");
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void waterAndObstruction(GameTestHelper test) {
        var l = test.getLevel();
        var g = place(test, P, HydroTier.SMALL, Direction.NORTH);
        var s = g.shaft();
        test.assertTrue(s.install(l, rotor(HydroTier.LARGE, RotorMaterial.IRON)) != HydroStatus.RUNNING, "Wrong tier");
        test.assertTrue(s.install(l, rotor(g.tier, RotorMaterial.REFINED_OBSIDIAN)) == HydroStatus.RUNNING, "Dry install");
        g.tick(l);
        test.assertTrue(g.status == HydroStatus.DRY && g.energy() == 0, "Dry generation");
        var cells = s.occupiedPlane().stream().filter(p -> !p.equals(g.shaftPos())).toList();
        l.setBlock(cells.get(0), Blocks.WATER.defaultBlockState(), 2);
        s.rescan();
        spinUp(s);
        g.tick(l);
        test.assertTrue(g.energy() == 160, "Single source");
        l.setBlock(cells.get(1), Blocks.SEAGRASS.defaultBlockState(), 2);
        for (int i = 2; i < 6; i++) l.setBlock(cells.get(i), Fluids.WATER.getFlowing(7, i >= 4).createLegacyBlock(), 2);
        s.rescan();
        g.tick(l);
        test.assertTrue(s.water.equals(new HydroMath.Water(2, 2, 2)) && g.generation() == 1200, "Mixed water " + s.water);
        for (var state : java.util.List.of(Blocks.GLASS.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState(),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true))) {
            l.setBlock(cells.get(6), state, 2);
            s.rescan();
            g.tick(l);
            test.assertTrue(g.status == HydroStatus.BLOCKED && g.generation() == 0, "Obstruction");
        }
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void wearReloadAndDrop(GameTestHelper test) {
        var l = test.getLevel();
        var registries = l.registryAccess();
        var g = place(test, P, HydroTier.SMALL, Direction.SOUTH);
        var s = g.shaft();
        fill(l, s);
        s.install(l, rotor(g.tier, RotorMaterial.REFINED_OBSIDIAN));
        spinUp(s);
        for (int i = 0; i < 19; i++) g.tick(l);
        s.loadWithComponents(s.saveWithoutMetadata(registries), registries);
        g.loadWithComponents(g.saveWithoutMetadata(registries), registries);
        var stack = ItemStack.parseOptional(registries, (CompoundTag) s.detach(l).save(registries));
        test.assertTrue(((RotorItem) stack.getItem()).remaining(stack) == 86400, "Truncated life");
        s.install(l, stack);
        spinUp(s);
        g.tick(l);
        test.assertTrue(((RotorItem) stack.getItem()).remaining(s.rotor()) == 86399 && g.energy() == 32000, "19+1");
        l.destroyBlock(g.getBlockPos(), true);
        int count = 0;
        for (ItemEntity entity : l.getEntitiesOfClass(ItemEntity.class, new AABB(g.getBlockPos()).inflate(3))) {
            if (entity.getItem().getItem() instanceof RotorItem item) {
                count += entity.getItem().getCount();
                test.assertTrue(item.remaining(entity.getItem()) == 86399, "Drop lost wear");
            }
        }
        test.assertTrue(count == 1 && l.getBlockEntity(g.shaftPos()) == null, "Drop count " + count);
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void reservation(GameTestHelper test) {
        var l = test.getLevel();
        var registries = l.registryAccess();
        var a = place(test, P.west(), HydroTier.SMALL, Direction.NORTH).shaft();
        var b = place(test, P.east(), HydroTier.SMALL, Direction.NORTH).shaft();
        var stack = rotor(a.tier, RotorMaterial.STEEL);
        a.install(l, stack);
        var index = HydroIndex.load(HydroIndex.get(l).save(new CompoundTag(), registries), registries);
        test.assertTrue(index.claim(l, b.owner(), b.occupiedPlane()) == HydroStatus.CONFLICT, "Lost saved claim");
        test.assertTrue(b.install(l, stack) == HydroStatus.CONFLICT, "Overlap");
        a.detach(l);
        test.assertTrue(b.install(l, stack) == HydroStatus.RUNNING, "Release");
        for (var first : HydroTier.values()) for (var second : HydroTier.values()) {
            var center = a.getBlockPos();
            var plane = first.plane(center, Direction.SOUTH);
            int distance = first.radius + second.radius;
            test.assertTrue(java.util.Collections.disjoint(plane, second.plane(center.east(distance + 1), Direction.NORTH))
                    && !java.util.Collections.disjoint(plane, second.plane(center.east(distance).above(distance), Direction.NORTH))
                    && !java.util.Collections.disjoint(plane, second.plane(center.east(first.radius), Direction.EAST)), "Intersection");
        }
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void largeFacesAndPower(GameTestHelper test) {
        var l = test.getLevel();
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            var g = place(test, P, HydroTier.LARGE, dir);
            var s = g.shaft();
            fill(l, s);
            test.assertTrue(s.install(l, rotor(g.tier, RotorMaterial.REFINED_OBSIDIAN)) == HydroStatus.RUNNING, "Large install");
            spinUp(s);
            for (int i = 0; i < 6; i++) g.tick(l);
            test.assertTrue(g.status == HydroStatus.FULL && g.energy() == 10000000, "Large capacity " + g.status);
            var fe = l.getCapability(Capabilities.EnergyStorage.BLOCK, g.outputPos(), dir.getOpposite());
            test.assertTrue(fe != null, "Missing rear port capability");
            test.assertTrue(l.getCapability(Capabilities.EnergyStorage.BLOCK, g.outputPos(), dir) == null
                    && l.getCapability(Capabilities.EnergyStorage.BLOCK, g.getBlockPos(), dir.getOpposite()) == null
                    && fe.receiveEnergy(10, false) == 0, "Wrong port");
            test.assertTrue(fe.extractEnergy(10000000, true) == 4000000 && fe.extractEnergy(100, false) == 100
                    && fe.extractEnergy(10000000, false) == 3999900 && fe.extractEnergy(2, false) == 0 && g.energy() == 6000000, "Transfer cap");
            l.destroyBlock(g.getBlockPos().above(2).east(), true);
            test.assertTrue(l.getBlockEntity(g.getBlockPos()) == null, "Main survived");
            for (var offset : HydroTier.SHELL) test.assertTrue(l.getBlockEntity(g.getBlockPos().offset(offset)) == null, "Ghost");
            for (var p : s.occupiedPlane()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void bufferAndWaterLimits(GameTestHelper test) {
        var l = test.getLevel();
        var registries = l.registryAccess();
        var g = place(test, P, HydroTier.SMALL, Direction.NORTH);
        var s = g.shaft();
        s.install(l, rotor(g.tier, RotorMaterial.REFINED_OBSIDIAN));
        for (var p : s.occupiedPlane()) if (!p.equals(g.shaftPos())) l.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
        s.rescan();
        spinUp(s);
        g.tick(l);
        test.assertTrue(g.energy() == 1280, "Source cap");
        var tag = g.saveWithoutMetadata(registries);
        tag.putInt("Energy", g.tier.capacity() - 1);
        g.loadWithComponents(tag, registries);
        g.tick(l);
        var rotorItem = (RotorItem) s.rotor().getItem();
        test.assertTrue(g.energy() == g.tier.capacity() && rotorItem.data(s.rotor()).wear() == 1281L * 95, "Partial credit");
        var paused = s.rotor().copy();
        g.tick(l);
        test.assertTrue(ItemStack.matches(paused, s.rotor()) && g.status == HydroStatus.FULL, "Full buffer wore rotor");
        var newRotor = rotor(g.tier, RotorMaterial.REFINED_OBSIDIAN);
        var item = (RotorItem) newRotor.getItem();
        for (int i = 0; i < 40; i++) item.generate(newRotor, 500, 2400);
        test.assertTrue(item.remaining(newRotor) == 86399, "Half load lifetime");
        long sum = 0, carry = 0, wear = 0;
        for (int i = 0; i < 89; i++) {
            var step = HydroMath.step(12345, 43, 89, 1, 1, 13000, 500, carry, wear);
            sum += step.energy(); carry = step.carry(); wear = step.wear();
        }
        test.assertTrue(sum == 12345L * 43 && carry == 0, "Custom efficiency normalization");
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void fullInventoryAndExplosion(GameTestHelper test) {
        var server = test.getLevel();
        var g = place(test, P, HydroTier.SMALL, Direction.WEST);
        var s = g.shaft();
        var stack = rotor(g.tier, RotorMaterial.STEEL);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Blocks.STONE, 64));
        player.setShiftKeyDown(true);
        s.install(server, stack);
        s.use(server, player, net.minecraft.world.InteractionHand.OFF_HAND);
        s.use(server, player, net.minecraft.world.InteractionHand.OFF_HAND);
        var area = new AABB(g.getBlockPos()).inflate(3);
        test.assertTrue(!s.installed() && server.getEntitiesOfClass(ItemEntity.class, area,
                e -> e.getItem().is(stack.getItem())).size() == 1, "Inventory overflow");
        s.install(server, stack);
        BlockPos pos = s.getBlockPos();
        var explosion = new Explosion(server, null, null, null, pos.getX(), pos.getY(), pos.getZ(),
                4, false, Explosion.BlockInteraction.DESTROY,
                ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, SoundEvents.GENERIC_EXPLODE);
        s.getBlockState().onExplosionHit(server, pos, explosion, (drop, dropPos) -> Block.popResource(server, dropPos, drop));
        server.destroyBlock(g.getBlockPos(), true);
        test.assertTrue(server.getEntitiesOfClass(ItemEntity.class, area,
                e -> e.getItem().is(stack.getItem())).size() == 2, "Rotor duplication or loss");
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void replacementAndRemoval(GameTestHelper test) {
        var l = test.getLevel();
        var registries = l.registryAccess();
        var g = place(test, P, HydroTier.LARGE, Direction.EAST);
        var s = g.shaft();
        s.install(l, rotor(g.tier, RotorMaterial.IRON));
        var axis = s.getBlockPos();
        var saved = s.saveWithoutMetadata(registries);
        var oldId = g.id;
        l.destroyBlock(g.getBlockPos(), false);
        var replacement = place(test, P, HydroTier.LARGE, Direction.EAST);
        var other = replacement.shaft();
        other.loadWithComponents(saved, registries);
        test.assertTrue(replacement.shaft() == null && !oldId.equals(replacement.id), "Stale link accepted");
        other.verify(l);
        test.assertTrue(l.getBlockEntity(axis) == null, "Orphan shaft survived");
        var index = HydroIndex.get(l);
        index.defer(g.getBlockPos(), oldId, true);
        replacement.tick(l);
        test.assertTrue(!replacement.isRemoved(), "Pending removal hit replacement");
        index.defer(g.getBlockPos(), replacement.id, true);
        replacement.tick(l);
        test.assertTrue(replacement.isRemoved(), "Deferred removal lost");
        test.succeed();
    }

    @GameTest(template = "hydro")
    public static void registrationAndRecipes(GameTestHelper test) {
        var manager = test.getLevel().getRecipeManager();
        var items = HydroRegistry.creativeItems();
        test.assertTrue(items.size() == 15 && new HashSet<>(items).size() == 15, "Creative tab");
        for (var item : items) {
            var id = item.getId();
            if (id.getPath().startsWith("dust")) continue;
            test.assertTrue(manager.byKey(id).isPresent(), "Missing recipe " + id);
        }
        for (String path : java.util.List.of("compressing/dust_reinforced_steel", "compressing/ingot_reinforced_steel",
                "smelting/reinforced_steel", "blasting/reinforced_steel", "crushing/reinforced_steel")) {
            test.assertTrue(manager.byKey(ResourceLocation.fromNamespaceAndPath("mekmg", path)).isPresent(), path);
        }
        test.succeed();
    }

    /** Time a controller-only pass separately from world ticks, IO, construction and player rendering. */
    @GameTest(template = "hydro_farm", batch = "hydro_load", timeoutTicks = 120)
    public static void denseStation(GameTestHelper test) {
        var server = test.getLevel();
        var machines = new java.util.ArrayList<HydroGeneratorBlockEntity>();
        var water = Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true)
                .setValue(BlockStateProperties.LEVEL, 0);
        for (HydroTier tier : HydroTier.values()) {
            int spacing = tier.radius * 2 + 1;
            for (int i = 0; i < 100; i++) {
                var base = new BlockPos(3 + i % 5 * spacing, (tier == HydroTier.LARGE ? 2 : 22) + i / 25 * spacing,
                        3 + (i / 5) % 5 * spacing);
                var g = place(test, base, tier, Direction.NORTH);
                var s = g.shaft();
                for (var p : s.occupiedPlane()) {
                    if (!p.equals(g.shaftPos())) server.setBlock(p, water, 18);
                }
                test.assertTrue(s.install(server, rotor(tier, RotorMaterial.REFINED_OBSIDIAN)) == HydroStatus.RUNNING, "Farm install " + base);
                spinUp(s);
                machines.add(g);
            }
        }
        long[] samples = new long[40];
        for (int step = 0; step < samples.length; step++) {
            int index = step;
            test.runAfterDelay(step + 2, () -> {
                for (var g : machines) {
                    var fe = server.getCapability(Capabilities.EnergyStorage.BLOCK, g.outputPos(), Direction.SOUTH);
                    test.assertTrue(fe != null, "Missing farm energy cap");
                    fe.extractEnergy(Integer.MAX_VALUE, false);
                }
                long start = System.nanoTime();
                for (var g : machines) g.tick(server);
                samples[index] = System.nanoTime() - start;
                for (var g : machines) test.assertTrue(g.status == HydroStatus.RUNNING && g.generation() == g.tier.power() * 4L / 5,
                        "Farm stopped " + g.getBlockPos() + " " + g.status);
            });
        }
        test.runAfterDelay(43, () -> {
            java.util.Arrays.sort(samples);
            com.mojang.logging.LogUtils.getLogger().info("Hydro 100+100 controller pass in microseconds, median {}, p95 {}, peak {}",
                    samples[19] / 1000, samples[37] / 1000, samples[39] / 1000);
            test.succeed();
        });
    }

    // Prime only the speed, so the steady-state power and durability tests remain exact.
    private static void spinUp(DriveShaftBlockEntity s) {
        for (int i = 0; i < HydroMath.FULL_SPEED; i++) s.advanceSpeed(true);
    }

    @GameTest(template = "hydro")
    public static void rotorRampAndPause(GameTestHelper test) {
        var l = test.getLevel();
        var g = place(test, P, HydroTier.SMALL, Direction.NORTH);
        var s = g.shaft();
        s.install(l, rotor(g.tier, RotorMaterial.REFINED_OBSIDIAN));
        var cell = s.occupiedPlane().stream().filter(p -> !p.equals(g.shaftPos())).findFirst().orElseThrow();
        l.setBlock(cell, Blocks.WATER.defaultBlockState(), 2);
        s.rescan();
        test.assertTrue(HydroMath.convertCarry(47500, 95000, 95000L * 1200) == 47500L * 1200,
                "Legacy carry conversion");
        test.assertTrue(!g.control.click(1) && s.speedPercent() == 0, "Hydro has no cycle");
        for (int i = 1; i <= 1200; i++) {
            g.tick(l);
            test.assertTrue(g.energy() == 160L * i * (i + 1) / 2400, "Incorrect ramp energy at " + i);
            if (i == 600) test.assertTrue(s.speedPercent() == 50 && g.generation() == 80, "Half speed");
        }
        test.assertTrue(s.speedPercent() == 100 && g.generation() == 160, "Full speed");
        g.control.click(0);
        var before = s.rotor().copy();
        for (int i = 0; i < 300; i++) g.tick(l);
        s.loadWithComponents(s.saveWithoutMetadata(l.registryAccess()), l.registryAccess());
        g.loadWithComponents(g.saveWithoutMetadata(l.registryAccess()), l.registryAccess());
        test.assertTrue(s.speedPercent() == 50 && g.control.paused(), "Reload during braking");
        for (int i = 0; i < 300; i++) g.tick(l);
        test.assertTrue(s.speedPercent() == 0 && g.energy() == 96080 && g.generation() == 0
                && ItemStack.matches(before, s.rotor()), "Paused rotor generated or wore out");
        g.control.click(0);
        for (int i = 0; i < 600; i++) g.tick(l);
        g.control.click(0);
        for (int i = 0; i < 150; i++) g.tick(l);
        g.control.click(0);
        for (int i = 0; i < 300; i++) g.tick(l);
        test.assertTrue(s.speedPercent() == 50 && g.generation() == 80, "Restart lost residual speed");
        s.detach(l);
        test.assertTrue(s.speedPercent() == 0, "Removed rotor retained speed");
        test.succeed();
    }
}
