package mekmg.machine.hydro;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public enum HydroTier {
    SMALL("", 1, 1_600, 160_000), LARGE("large_", 2, 2_000_000, 10_000_000);

    public final String prefix;
    public final int radius, cells, defaultPower, defaultCapacity;
    public static final List<BlockPos> SHELL = BlockPos.betweenClosedStream(-1, 0, -1, 1, 2, 1)
            .filter(p -> !p.equals(BlockPos.ZERO)).map(BlockPos::immutable).toList();

    HydroTier(String prefix, int radius, int power, int capacity) {
        this.prefix = prefix;
        this.radius = radius;
        cells = 4 * radius * (radius + 1);
        defaultPower = power;
        defaultCapacity = capacity;
    }

    public int power() { return HydroConfig.POWER.get(this).get(); }
    public int capacity() { return Math.max(power(), HydroConfig.CAPACITY.get(this).get()); }
    public BlockPos axis(BlockPos base, Direction front) { return base.above(radius - 1).relative(front, radius); }
    public BlockPos port(BlockPos base, Direction front) { return axis(base, front.getOpposite()).relative(front); }

    public List<BlockPos> plane(BlockPos axis, Direction front) {
        List<BlockPos> plane = new ArrayList<>(cells + 1);
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                plane.add(axis.relative(front.getClockWise(), x).above(y));
            }
        }
        return List.copyOf(plane);
    }
}
