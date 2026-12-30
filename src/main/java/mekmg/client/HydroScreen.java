package mekmg.client;

import mekmg.machine.RunControl;
import mekmg.machine.hydro.HydroGeneratorMenu;
import mekmg.machine.hydro.HydroStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class HydroScreen extends AbstractContainerScreen<HydroGeneratorMenu> {
    private static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/base.png");
    private static final ResourceLocation LCD = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/inner_screen.png");

    private static final ResourceLocation SLOT = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/slot/normal.png");
    private static final int GREEN = 0x3CFE9A;
    private static final int WATER = 0x70D8FF;
    private static final int WHITE = 0xE8F2EF;
    private static final int AMBER = 0xFFCB75;

    HydroScreen(HydroGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 196;
        imageHeight = 164;
    }

    private void panel(GuiGraphics g, int x, int y, int width, int height) {
        g.blitNineSlicedSized(LCD, leftPos + x, topPos + y, width, height,
                32, 32, 256, 256, 0, 0, 256, 256);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.blitNineSlicedSized(BASE, leftPos, topPos, imageWidth, imageHeight,
                4, 4, 256, 256, 0, 0, 256, 256);
        RunTab.draw(g, leftPos, topPos, menu.mode(), RunTab.contains(mouseX - leftPos, mouseY - topPos));
        panel(g, 8, 16, 156, 30);
        panel(g, 32, 50, 132, 26);
        g.blit(SLOT, leftPos + 10, topPos + 54, 0, 0, 18, 18, 18, 18);
        panel(g, 8, 81, 180, 75);
        var d = menu.data();
        if (d != null) GeneratorGauge.energy(g, leftPos + 170, topPos + 16, d.energy(), d.capacity());
    }

    private void centered(GuiGraphics g, Component text, int x, int y, int width, int color) {
        int length = font.width(text);
        float scale = Math.min(1F, (float) width / Math.max(1, length));
        g.pose().pushPose();
        g.pose().translate(x + (width - length * scale) / 2, y + 4 * (1 - scale), 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private static void meter(GuiGraphics g, int x, int y, int width, int value, int max, int color) {
        int filled = (int) Math.max(0, Math.min(width, (long) width * value / Math.max(1, max)));
        g.fill(x, y, x + width, y + 3, 0xFF405052);
        if (filled > 0) g.fill(x, y, x + filled, y + 3, 0xFF000000 | color);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        centered(g, title, 8, 5, 180, 0x353535);
        var d = menu.data();
        if (d == null) return;
        centered(g, menu.mode() == RunControl.Mode.PAUSED ? RunTab.label(menu.mode()) : d.status().text(), 12, 21, 148, d.status() == HydroStatus.RUNNING ? WHITE : AMBER);
        centered(g, Component.literal(String.format("%,d FE/t", d.generation())), 12, 33, 148, GREEN);

        if (d.rotorId() != 0) {
            ItemStack rotor = new ItemStack(Item.byId(d.rotorId()));
            g.renderItem(rotor, 11, 55);
            centered(g, rotor.getHoverName(), 36, 53, 124, WHITE);
            centered(g, Component.translatable("hydro.mekmg.life", d.efficiency(), d.remaining(), d.life()),
                    36, 63, 124, GREEN);
            meter(g, 36, 72, 124, d.remaining(), d.life(), GREEN);
        } else {
            centered(g, Component.translatable("hydro.mekmg.empty_rotor"), 36, 59, 124, WHITE);
        }

        int wet = d.sources() + d.flows() + d.falls();
        int percent = Math.round(100F * wet / Math.max(1, d.cells()));
        centered(g, Component.translatable("hydro.mekmg.water", d.sources(), d.flows(), d.falls()), 14, 87, 168, WHITE);
        centered(g, Component.translatable("hydro.mekmg.coverage", wet, d.cells(), percent), 14, 100, 168, WATER);
        meter(g, 15, 111, 166, wet, d.cells(), WATER);
        centered(g, Component.translatable("hydro.mekmg.load", d.loadPercent()), 14, 118, 168, GREEN);
        meter(g, 15, 129, 166, d.loadPercent(), 100, GREEN);
        centered(g, Component.translatable("hydro.mekmg.speed", menu.speedPercent()), 14, 136, 168, AMBER);
        meter(g, 15, 147, 166, menu.speedPercent(), 100, AMBER);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return RunTab.click(menu, mouseX - leftPos, mouseY - topPos, button, false)
                || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        if (RunTab.contains(mouseX - leftPos, mouseY - topPos)) {
            RunTab.tooltip(g, font, mouseX, mouseY, menu.mode(), -1);
            return;
        }
        var d = menu.data();
        if (d == null) return;
        if (isHovering(170, 16, 18, 60, mouseX, mouseY)) {
            g.renderTooltip(font, Component.literal(String.format("%,d / %,d FE", d.energy(), d.capacity())), mouseX, mouseY);
        } else if (isHovering(10, 54, 18, 18, mouseX, mouseY)) {
            g.renderTooltip(font, font.split(Component.translatable("hydro.mekmg.rotor_hint"), 160), mouseX, mouseY);
        }
    }
}
