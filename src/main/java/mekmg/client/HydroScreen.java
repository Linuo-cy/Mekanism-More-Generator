package mekmg.client;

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

    HydroScreen(HydroGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 216;
        imageHeight = 158;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.blitNineSlicedSized(BASE, leftPos, topPos, imageWidth, imageHeight, 4, 4, 256, 256, 0, 0, 256, 256);
        g.blitNineSlicedSized(LCD, leftPos+7, topPos+20, imageWidth-14, 130, 32, 32, 256, 256, 0, 0, 256, 256);
    }

    private void line(GuiGraphics g, int x, int y, Component text, int color) {
        float scale = Math.min(1, (imageWidth - x - 14F) / Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,0,0,color,false);
        g.pose().popPose();
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        line(g,10,7,title,0x353535);
        var d = menu.data();
        if (d == null) return;
        int green=0x55ffc4, white=0xe8f2ef;
        line(g,15,28,d.status().text(),d.status()==HydroStatus.RUNNING ? green : 0xffcb75);
        line(g,15,42,Component.literal(d.generation()+" FE/t"),green);
        line(g,15,55,Component.literal(d.energy()+" / "+d.capacity()+" FE"),white);
        g.fill(15,67,201,72,0xff1b3233);
        g.fill(15,67,15+(int)Math.min(186,186L*d.energy()/d.capacity()),72,0xff43de9f);
        if (d.rotorId()!=0) {
            ItemStack rotor = new ItemStack(Item.byId(d.rotorId()));
            g.renderItem(rotor,15,81);
            line(g,38,78,rotor.getHoverName(),white);
            line(g,38,91,Component.translatable("hydro.mekmg.life",d.efficiency(),d.remaining(),d.life()),green);
        } else line(g,15,85,Component.translatable("hydro.mekmg.rotor_hint"),white);
        line(g,15,108,Component.translatable("hydro.mekmg.water",d.sources(),d.flows(),d.falls()),white);
        int total=d.sources()+d.flows()+d.falls();
        line(g,15,121,Component.translatable("hydro.mekmg.coverage",total,d.cells(),Math.round(100F*total/d.cells())),white);
        line(g,15,134,Component.translatable("hydro.mekmg.load",d.loadPercent()),green);
    }
}
