package mekmg.machine.hydro;

import java.math.BigInteger;

/** Integer accounting. A durability point costs 20*P*E units; one delivered FE costs maxEfficiency units. */
public final class HydroMath {
    private HydroMath() {}

    public static final int FULL_SPEED = 60 * 20;
    public static final int BRAKE = FULL_SPEED / (30 * 20);

    public static long convertCarry(long carry, long previous, long scale) {
        if (previous <= 0 || carry <= 0 || carry >= previous) return 0;
        if (previous == scale) return carry;
        // Legacy rotors and changed configurations can have a different FE denominator.
        return BigInteger.valueOf(carry).multiply(BigInteger.valueOf(scale))
                .divide(BigInteger.valueOf(previous)).longValueExact();
    }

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
        return step(power, efficiency, best, weight, threshold, space, remaining, carry, wear, FULL_SPEED);
    }

    public static Step step(int power, int efficiency, int best, int weight, int threshold,
                            int space, int remaining, long carry, long wear, int speed) {
        long rate = (long) power * efficiency;
        long point = rate * 20;
        long base = (long) threshold * best;
        long denominator = base * FULL_SPEED;
        long request = rate * Math.min(weight, threshold);
        if (space <= 0 || request == 0 || remaining <= 0 || speed <= 0) return new Step(0, 0, carry, wear, 0);
        // Split before multiplying by speed. The full numerator can exceed Long.MAX_VALUE.
        speed = Math.min(speed, FULL_SPEED);
        long scaled = request / base * speed;
        long whole = scaled / FULL_SPEED;
        long fraction = scaled % FULL_SPEED * base + request % base * speed;
        long raw = fraction + carry;
        int accepted = (int) Math.min(space, whole + raw / denominator);
        // Even at minimum efficiency, at most five points can be spent by a rounded-up tick.
        long budget = point * Math.min(remaining, 6) - wear;
        boolean last = remaining <= 6 && (long) accepted >= budget / best;
        if (last) accepted = (int) (budget / best);
        long spent = wear + (long) accepted * best;
        int display = (int) Math.min(space, whole + (fraction + denominator / 2) / denominator);
        return new Step(accepted, last ? accepted : display, last ? 0 : raw % denominator,
                last ? 0 : spent % point, last ? remaining : (int) (spent / point));
    }
}
