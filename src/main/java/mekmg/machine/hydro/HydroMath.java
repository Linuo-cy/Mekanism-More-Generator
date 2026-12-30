package mekmg.machine.hydro;

import java.math.BigInteger;

/** Integer accounting. A durability point costs 20*P*E units; one delivered FE costs maxEfficiency units. */
public final class HydroMath {
    private HydroMath() {}

    public record Water(int sources, int flows, int falls) {
        public static final Water DRY = new Water(0, 0, 0);
        public int total() { return sources + flows + falls; }
        public int weight() {
            return sources * HydroConfig.SOURCE.get() + flows * HydroConfig.FLOW.get() + falls * HydroConfig.FALL.get();
        }
    }

    public record Step(int energy, int display, long carry, long wear, int used) {}

    // Only used for changed settings. Round wear up to avoid gaining life through migration.
    public static long rescale(long value, long oldScale, long scale) {
        if (oldScale <= 0 || value <= 0) return 0;
        if (oldScale == scale) return Math.min(value, scale - 1);
        return BigInteger.valueOf(Math.min(value, oldScale - 1)).multiply(BigInteger.valueOf(scale))
                .add(BigInteger.valueOf(oldScale - 1)).divide(BigInteger.valueOf(oldScale)).longValueExact();
    }

    public static Step step(int power, int efficiency, int best, int weight, int threshold,
                            int space, int remaining, long carry, long wear) {
        // Config bounds: P*E <= 107374182300; threshold <= 240000; denominator <= 24000000.
        long rate = (long) power * efficiency;
        long point = rate * 20;
        long denominator = (long) threshold * best;
        long request = rate * Math.min(weight, threshold);
        if (space <= 0 || request == 0 || remaining <= 0) return new Step(0, 0, carry, wear, 0);
        long raw = request + carry;
        int accepted = (int) Math.min(space, raw / denominator);
        // Even at minimum efficiency, at most five points can be spent by a rounded-up tick.
        long budget = point * Math.min(remaining, 6) - wear;
        boolean last = remaining <= 6 && (long) accepted >= budget / best;
        if (last) accepted = (int) (budget / best);
        long spent = wear + (long) accepted * best;
        int display = (int) Math.min(space, (request + denominator / 2) / denominator);
        return new Step(accepted, last ? accepted : display, last ? 0 : raw % denominator,
                last ? 0 : spent % point, last ? remaining : (int) (spent / point));
    }
}
