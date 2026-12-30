package mekmg.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mekmg.machine.GeneratorMenu;
import mekmg.machine.RunControl.Mode;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

public final class RunTab {
    private static final ResourceLocation HOLDER = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/holder_left.png");
    private static final int X = -26;
    private static final int Y = 34;

    private RunTab() {}

    public static boolean contains(double x, double y) {
        return x >= X && x < 0 && y >= Y && y < Y + 26;
    }

    public static boolean click(GeneratorMenu menu, double x, double y, int button, boolean cyclic) {
        if (!contains(x, y)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode != null && (button == 0 || button == 1 && cyclic && menu.mode() != Mode.PAUSED)) {
            mc.gameMode.handleInventoryButtonClick(menu.containerId, button);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
        }
        return true;
    }

    public static void draw(GuiGraphics g, int left, int top, Mode mode, boolean hover) {
        int x = left + X, y = top + Y;
        GuiNineSlice.blitNineSlicedSized(g, HOLDER, x, y, 26, 26, 4, 4, 26, 9, 0, 0, 26, 9);
        x += 5;
        y += 4;
        g.fill(x, y, x + 18, y + 18, 0xFF525252);
        g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 17, y + 17, hover ? 0xFF39474A : 0xFF192124);
        switch (mode) {
            case ENABLED -> {
                for (int i = 0; i < 9; i++) {
                    int half = 5 - i / 2;
                    g.fill(x + 5 + i, y + 9 - half, x + 6 + i, y + 9 + half, 0xFF3CFE9A);
                }
            }
            case PAUSED -> {
                g.fill(x + 5, y + 4, x + 8, y + 14, 0xFFFF786A);
                g.fill(x + 10, y + 4, x + 13, y + 14, 0xFFFF786A);
            }
            case FINISH_CYCLE -> {
                for (int i = 0; i < 5; i++) {
                    int inset = Math.max(0, i - 1);
                    g.fill(x + 5 + inset, y + 4 + i, x + 13 - inset, y + 5 + i, 0xFFFFCB75);
                    g.fill(x + 5 + inset, y + 13 - i, x + 13 - inset, y + 14 - i, 0xFFFFCB75);
                }
            }
        }
    }

    public static Component label(Mode mode) {
        return Component.translatable(switch (mode) {
            case ENABLED -> "gui.mekmg.run.enabled";
            case PAUSED -> "gui.mekmg.run.paused";
            case FINISH_CYCLE -> "gui.mekmg.run.finish";
        });
    }

    public static void tooltip(GuiGraphics g, Font font, int x, int y, Mode mode, int remaining) {
        List<Component> lines = new ArrayList<>();
        lines.add(label(mode));
        lines.add(Component.translatable(mode == Mode.PAUSED ? "gui.mekmg.run.resume" : "gui.mekmg.run.pause")
                .withStyle(ChatFormatting.GRAY));
        if (remaining >= 0 && mode != Mode.PAUSED) {
            boolean pending = mode == Mode.FINISH_CYCLE;
            lines.add(Component.translatable(pending ? "gui.mekmg.run.cancel" : "gui.mekmg.run.schedule")
                    .withStyle(ChatFormatting.GRAY));
            if (pending) lines.add(Component.translatable("gui.mekmg.run.remaining", String.format("%.1f", remaining / 20.0))
                    .withStyle(ChatFormatting.GOLD));
        }
        g.renderTooltip(font, lines, Optional.empty(), x, y);
    }
}
