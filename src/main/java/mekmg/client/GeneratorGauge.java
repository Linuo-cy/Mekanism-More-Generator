package mekmg.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import mekmg.MekMG;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;

public final class GeneratorGauge {
    private static final ResourceLocation GAUGE_OVERLAY = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/gauge/standard.png");
    private static final ResourceLocation BAR_BASE = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/bar/base.png");
    private static final ResourceLocation ENERGY_FILL = ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "gui/bar/energy");
    private static final int GAUGE_W = 18;
    private static final int GAUGE_H = 60;

    private GeneratorGauge() {}

    public static void energy(GuiGraphics graphics, int x, int y, int energy, int energyCapacity) {
        graphics.blitNineSlicedSized(BAR_BASE, x, y, GAUGE_W, GAUGE_H, 2, 2, 5, 5, 0, 0, 5, 5);

        int innerW = GAUGE_W - 2;
        int innerH = GAUGE_H - 2;
        graphics.fill(x + 1, y + 1, x + 1 + innerW, y + 1 + innerH, 0xFF000000);

        int fillH = energyCapacity > 0 ? Mth.clamp((int) ((long) energy * innerH / energyCapacity), 0, innerH) : 0;
        if (fillH > 0) {
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ENERGY_FILL);
            if (sprite != null) {
                drawTiledSpriteUp(graphics, x + 1, y + 1 + innerH, innerW, fillH, sprite, 1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        graphics.blit(GAUGE_OVERLAY, x + 1, y + 1, 0, 0, innerW, innerH, 16, 58);
    }

    public static void drawTiledSpriteUp(GuiGraphics graphics, int x, int bottomY, int width, int fillHeight,
                                          TextureAtlasSprite sprite, float r, float g, float b, float a) {
        if (width <= 0 || fillHeight <= 0) {
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, sprite.atlasLocation());
        RenderSystem.setShaderColor(r, g, b, a);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        Matrix4f matrix = graphics.pose().last().pose();

        int remaining = fillHeight;
        int currentBottom = bottomY;
        while (remaining > 0) {
            int drawH = Math.min(16, remaining);
            int drawTop = currentBottom - drawH;
            float vTop = v1 - (v1 - v0) * (drawH / 16.0F);

            buffer.vertex(matrix, x, currentBottom, 0.0F).uv(u0, v1).endVertex();
            buffer.vertex(matrix, x + width, currentBottom, 0.0F).uv(u1, v1).endVertex();
            buffer.vertex(matrix, x + width, drawTop, 0.0F).uv(u1, vTop).endVertex();
            buffer.vertex(matrix, x, drawTop, 0.0F).uv(u0, vTop).endVertex();

            currentBottom -= drawH;
            remaining -= drawH;
        }

        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

}
