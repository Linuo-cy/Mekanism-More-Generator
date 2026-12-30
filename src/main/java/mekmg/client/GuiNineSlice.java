package mekmg.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Divisor;
import it.unimi.dsi.fastutil.ints.IntIterator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 1.21.1 replacement for the removed GuiGraphics#blitNineSlicedSized helper,
 * matching Mekanism's nine-slice rendering of its raw GUI chrome textures.
 */
public final class GuiNineSlice {

    private GuiNineSlice() {
    }

    public static void blitNineSlicedSized(GuiGraphics guiGraphics, ResourceLocation texture,
                                           int x, int y, int width, int height,
                                           int sliceWidth, int sliceHeight,
                                           int uWidth, int vHeight, int uOffset, int vOffset,
                                           int textureWidth, int textureHeight) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        Matrix4f matrix = guiGraphics.pose().last().pose();

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);

        int cornerWidth = Math.min(sliceWidth, width / 2);
        int edgeWidth = Math.min(sliceWidth, width / 2);
        int cornerHeight = Math.min(sliceHeight, height / 2);
        int edgeHeight = Math.min(sliceHeight, height / 2);

        if (width == uWidth && height == vHeight) {
            blit(buffer, matrix, x, y, uOffset, vOffset, width, height, textureWidth, textureHeight);
        } else if (height == vHeight) {
            blit(buffer, matrix, x, y, uOffset, vOffset, cornerWidth, height, textureWidth, textureHeight);
            blitRepeating(buffer, matrix, x + cornerWidth, y, width - edgeWidth - cornerWidth, height,
                    uOffset + cornerWidth, vOffset, uWidth - edgeWidth - cornerWidth, vHeight, textureWidth, textureHeight);
            blit(buffer, matrix, x + width - edgeWidth, y, uOffset + uWidth - edgeWidth, vOffset, edgeWidth, height, textureWidth, textureHeight);
        } else if (width == uWidth) {
            blit(buffer, matrix, x, y, uOffset, vOffset, width, cornerHeight, textureWidth, textureHeight);
            blitRepeating(buffer, matrix, x, y + cornerHeight, width, height - edgeHeight - cornerHeight,
                    uOffset, vOffset + cornerHeight, uWidth, vHeight - edgeHeight - cornerHeight, textureWidth, textureHeight);
            blit(buffer, matrix, x, y + height - edgeHeight, uOffset, vOffset + vHeight - edgeHeight, width, edgeHeight, textureWidth, textureHeight);
        } else {
            blit(buffer, matrix, x, y, uOffset, vOffset, cornerWidth, cornerHeight, textureWidth, textureHeight);
            blitRepeating(buffer, matrix, x + cornerWidth, y, width - edgeWidth - cornerWidth, cornerHeight,
                    uOffset + cornerWidth, vOffset, uWidth - edgeWidth - cornerWidth, cornerHeight, textureWidth, textureHeight);
            blit(buffer, matrix, x + width - edgeWidth, y, uOffset + uWidth - edgeWidth, vOffset, edgeWidth, cornerHeight, textureWidth, textureHeight);

            blit(buffer, matrix, x, y + height - edgeHeight, uOffset, vOffset + vHeight - edgeHeight, cornerWidth, edgeHeight, textureWidth, textureHeight);
            blitRepeating(buffer, matrix, x + cornerWidth, y + height - edgeHeight, width - edgeWidth - cornerWidth, edgeHeight,
                    uOffset + cornerWidth, vOffset + vHeight - edgeHeight, uWidth - edgeWidth - cornerWidth, edgeHeight, textureWidth, textureHeight);
            blit(buffer, matrix, x + width - edgeWidth, y + height - edgeHeight, uOffset + uWidth - edgeWidth, vOffset + vHeight - edgeHeight, edgeWidth, edgeHeight, textureWidth, textureHeight);

            blitRepeating(buffer, matrix, x, y + cornerHeight, cornerWidth, height - edgeHeight - cornerHeight,
                    uOffset, vOffset + cornerHeight, cornerWidth, vHeight - edgeHeight - cornerHeight, textureWidth, textureHeight);
            blitRepeating(buffer, matrix, x + cornerWidth, y + cornerHeight, width - edgeWidth - cornerWidth, height - edgeHeight - cornerHeight,
                    uOffset + cornerWidth, vOffset + cornerHeight, uWidth - edgeWidth - cornerWidth, vHeight - edgeHeight - cornerHeight, textureWidth, textureHeight);
            blitRepeating(buffer, matrix, x + width - edgeWidth, y + cornerHeight, cornerWidth, height - edgeHeight - cornerHeight,
                    uOffset + uWidth - edgeWidth, vOffset + cornerHeight, edgeWidth, vHeight - edgeHeight - cornerHeight, textureWidth, textureHeight);
        }

        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void blit(BufferBuilder buffer, Matrix4f matrix, int x, int y,
                             float uOffset, float vOffset, int width, int height,
                             int textureWidth, int textureHeight) {
        if (width <= 0 || height <= 0) {
            return;
        }
        buffer.addVertex(matrix, x, y, 0.0F).setUv(uOffset / textureWidth, vOffset / textureHeight);
        buffer.addVertex(matrix, x, y + height, 0.0F).setUv(uOffset / textureWidth, (vOffset + height) / textureHeight);
        buffer.addVertex(matrix, x + width, y + height, 0.0F).setUv((uOffset + width) / textureWidth, (vOffset + height) / textureHeight);
        buffer.addVertex(matrix, x + width, y, 0.0F).setUv((uOffset + width) / textureWidth, vOffset / textureHeight);
    }

    private static void blitRepeating(BufferBuilder buffer, Matrix4f matrix,
                                      int x, int y, int width, int height,
                                      int uOffset, int vOffset, int sourceWidth, int sourceHeight,
                                      int textureWidth, int textureHeight) {
        if (width <= 0 || height <= 0 || sourceWidth <= 0 || sourceHeight <= 0) {
            return;
        }
        int curX = x;
        for (IntIterator xIt = slices(width, sourceWidth); xIt.hasNext(); ) {
            int stepW = xIt.nextInt();
            int dx = (sourceWidth - stepW) / 2;
            int curY = y;
            for (IntIterator yIt = slices(height, sourceHeight); yIt.hasNext(); ) {
                int stepH = yIt.nextInt();
                int dy = (sourceHeight - stepH) / 2;
                blit(buffer, matrix, curX, curY, uOffset + dx, vOffset + dy, stepW, stepH, textureWidth, textureHeight);
                curY += stepH;
            }
            curX += stepW;
        }
    }

    private static IntIterator slices(int target, int total) {
        int count = Mth.positiveCeilDiv(target, total);
        return new Divisor(target, count);
    }
}
