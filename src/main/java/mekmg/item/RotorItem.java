package mekmg.item;

import java.util.List;
import mekmg.MekMGDataComponents;
import mekmg.MekMGDataComponents.RotorData;
import mekmg.machine.hydro.HydroConfig;
import mekmg.machine.hydro.HydroMath;
import mekmg.machine.hydro.HydroTier;
import mekmg.machine.hydro.RotorMaterial;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Custom integer wear stored in DataComponent prevents vanilla repair, enchanting and short-sized damage sync. */
public final class RotorItem extends Item {
    public final HydroTier tier;
    public final RotorMaterial material;

    public RotorItem(HydroTier tier, RotorMaterial material) {
        super(new Properties().stacksTo(1).setNoRepair());
        this.tier = tier;
        this.material = material;
    }

    public RotorData data(ItemStack stack) {
        return stack.getOrDefault(MekMGDataComponents.ROTOR_DATA, RotorData.EMPTY);
    }

    public int remaining(ItemStack stack) {
        int used = Math.max(0, data(stack).used());
        return Math.max(0, material.life() - used);
    }

    @Override public boolean isEnchantable(ItemStack stack) { return false; }
    @Override public boolean isBookEnchantable(ItemStack stack, ItemStack book) { return false; }

    public HydroMath.Step generate(ItemStack stack, int weight, int space) {
        return generate(stack, weight, space, HydroMath.FULL_SPEED);
    }

    public HydroMath.Step generate(ItemStack stack, int weight, int space, int speed) {
        RotorData t = data(stack);
        int power = tier.power(), efficiency = material.efficiency(), best = HydroConfig.best();
        int threshold = tier.cells * HydroConfig.THRESHOLD.get();
        long point = 20L * power * efficiency;
        long denominator = (long) best * threshold * HydroMath.FULL_SPEED;
        long wear = HydroMath.rescale(t.wear(), t.point(), point);
        long oldDenominator = t.denominator();
        long carry = HydroMath.convertCarry(t.carry(), oldDenominator, denominator);
        int left = remaining(stack);
        var step = HydroMath.step(power, efficiency, best, weight, threshold, space, left, carry, wear, speed);
        stack.set(MekMGDataComponents.ROTOR_DATA, new RotorData(
                material.life() - left + step.used(),
                step.wear(),
                point,
                step.carry(),
                denominator));
        return step;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) { return remaining(stack) < material.life(); }

    @Override
    public int getBarWidth(ItemStack stack) { return Math.round(13F * remaining(stack) / material.life()); }

    @Override
    public int getBarColor(ItemStack stack) { return 0x31d2b5; }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("hydro.mekmg.fit", tier.radius * 2 + 1,
                Component.translatable("block.mekmg." + tier.prefix + "hydro_generator")));
        lines.add(Component.translatable("hydro.mekmg.life", material.efficiency(), remaining(stack), material.life()));
        lines.add(Component.translatable("hydro.mekmg.rotor_hint"));
    }
}
