package mekmg.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.NotNull;

/**
 * Ion exchange membrane component with finite durability (1 point consumed when a cycle starts).
 */
public class MembraneItem extends Item {

    public MembraneItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isEnchantable(@NotNull ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(@NotNull ItemStack stack, @NotNull ItemStack book) {
        return false;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull Item.TooltipContext context,
                                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        int max = stack.getMaxDamage();
        if (max > 0) {
            int remaining = Math.max(0, max - stack.getDamageValue());
            tooltip.add(Component.translatable("item.mekmg.membrane.durability", remaining, max)
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
