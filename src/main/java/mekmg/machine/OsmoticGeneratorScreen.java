package mekmg.machine;

import mekmg.client.RunTab;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mekanism.api.RelativeSide;
import mekmg.MekMG;
import mekmg.client.GuiNineSlice;
import mekmg.network.PacketSideConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

public class OsmoticGeneratorScreen extends AbstractContainerScreen<OsmoticGeneratorMenu> {

    // Native Mekanism GUI chrome textures (mekanism is a mandatory runtime dependency,
    // so referencing mekanism:gui/* ensures pixel-identical styling and resource pack compatibility)
    private static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/base.png");
    private static final ResourceLocation SHADOW = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/shadow.png");
    private static final ResourceLocation HOLDER_LEFT = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/holder_left.png");
    private static final ResourceLocation INNER_SCREEN = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/inner_screen.png");
    private static final ResourceLocation MEK_BUTTON = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/button.png");
    private static final ResourceLocation CLOSE_ICON = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/button/close.png");
    private static final ResourceLocation CLEAR_SIDES_ICON = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/button/clear_sides.png");
    private static final ResourceLocation ENERGY_TAB_FE = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/tabs/energy_info_fe.png");
    private static final ResourceLocation ENERGY_TAB_J = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/tabs/energy_info_j.png");
    private static final ResourceLocation CONFIG_ICON = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/configuration.png");
    private static final ResourceLocation ENERGY_ICON = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/energy.png");
    private static final ResourceLocation FLUIDS_ICON = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/fluids.png");
    private static final ResourceLocation ITEMS_ICON = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/items.png");
    private static final ResourceLocation SLOT_NORMAL = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/slot/normal.png");
    private static final ResourceLocation SLOT_OUTPUT = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/slot/output.png");
    private static final ResourceLocation PROGRESS = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/progress/small_right.png");
    private static final ResourceLocation GAUGE_FRAME = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/gauge/normal.png");
    private static final ResourceLocation GAUGE_OVERLAY = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/gauge/standard.png");
    private static final ResourceLocation BAR_BASE = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/bar/base.png");
    /** Animated energy liquid sprite stitched into the block atlas. */
    private static final ResourceLocation ENERGY_FILL = ResourceLocation.fromNamespaceAndPath(MekMG.MODID, "gui/bar/energy");

    // External left-side Mekanism ear tabs (matches GuiSideConfigurationTab & GuiEnergyTab)
    private static final int SIDE_TAB_X = -26;
    private static final int SIDE_TAB_W = 26;
    private static final int SIDE_TAB_H = 26;
    private static final int CONFIG_TAB_Y = 6;
    private static final int ENERGY_TAB_Y = 137;

    // Main panel geometry (176x166 standard Mekanism layout, zero overlapping bounding boxes)
    private static final int GAUGE_X1 = 25;
    private static final int GAUGE_X2 = 120;
    private static final int ENERGY_X = 149;
    private static final int GAUGE_Y = 13;
    private static final int GAUGE_W = 18;
    private static final int GAUGE_H = 60;

    /** Mekanism-style LCD generation rate screen centered between the fluid gauges. */
    private static final int EFF_X = 46;
    private static final int EFF_Y = 18;
    private static final int LARGE_EFF_Y = 14;
    private static final int EFF_W = 71;
    private static final int EFF_H = 14;

    private static final int ARROW_X = 67;
    private static final int ARROW_Y = 39;
    private static final int LARGE_ARROW_X = 86;
    private static final int LARGE_ARROW_Y = 37;
    private static final int ARROW_W = 28;
    private static final int ARROW_H = 8;

    private static final int[][] LARGE_MEMBRANE_SLOTS = {
            {45, 33}, {63, 33},
            {45, 51}, {63, 51}
    };
    private static final int LARGE_SALT_SLOT_X = 91;
    private static final int LARGE_SALT_SLOT_Y = 51;

    // Authentic Mekanism GuiSideConfiguration window geometry (156x135)
    private static final int WIN_W = 156;
    private static final int WIN_H = 135;
    private static final int CLOSE_X = 6;
    private static final int CLOSE_Y = 6;
    private static final int CLOSE_SIZE = 8;
    private static final int TYPE_SCREEN_X = 41;
    private static final int TYPE_SCREEN_Y = 25;
    private static final int TYPE_SCREEN_W = 74;
    private static final int TYPE_SCREEN_H = 12;
    private static final int CLEAR_BTN_X = 136;
    private static final int CLEAR_BTN_Y = 95;
    private static final int CLEAR_BTN_SIZE = 14;

    // External left-side GuiConfigTypeTab ear tabs on the config window
    private static final int TYPE_TAB_OFFSET_X = -26;
    private static final int TYPE_TAB_START_Y = 2;
    private static final int TYPE_TAB_STEP_Y = 28;
    private static final int[] TYPE_TAB_COLORS = {
            0xFF59C15F, // TAB_ENERGY_CONFIG
            0xFF366BD0, // TAB_FLUID_CONFIG
            0xFFCFCFCF  // TAB_ITEM_CONFIG
    };
    private static final ResourceLocation[] TYPE_TAB_ICONS = {
            ENERGY_ICON, FLUIDS_ICON, ITEMS_ICON
    };

    private static final int SIDE_BTN_SIZE = 22;
    private static final SideButtonDef[] SIDE_BUTTONS = {
            new SideButtonDef(RelativeSide.TOP, 68, 46),
            new SideButtonDef(RelativeSide.LEFT, 45, 69),
            new SideButtonDef(RelativeSide.FRONT, 68, 69),
            new SideButtonDef(RelativeSide.RIGHT, 91, 69),
            new SideButtonDef(RelativeSide.BACK, 45, 92),
            new SideButtonDef(RelativeSide.BOTTOM, 68, 92)
    };

    private static final int LABEL_COLOR = 0x404040;
    private static final int SCREEN_TEXT_COLOR = 0xFF3CFE9A;

    private final Map<RelativeSide, ItemStack> adjacentBlocks = new EnumMap<>(RelativeSide.class);

    private boolean configOpen;
    /** Display unit for energy/generation rate: false = FE, true = J (1 FE = 2.5 J, Mekanism's default ratio). */
    private boolean useJoules;
    private int selectedType;
    /** Config window position relative to the GUI origin (default centered like Mekanism GuiSideConfigurationTab). */
    private int winX = (176 - WIN_W) / 2;
    private int winY = 15;
    private boolean dragging;
    private int windowClickButton = -1;
    private double dragOffsetX;
    private double dragOffsetY;

    public OsmoticGeneratorScreen(OsmoticGeneratorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.titleLabelY = 4;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 74;
    }

    @Override
    protected void init() {
        super.init();
        refreshAdjacentBlocks();
    }

    private void refreshAdjacentBlocks() {
        adjacentBlocks.clear();
        Level level = menu.blockEntity.getLevel();
        Minecraft mc = Minecraft.getInstance();
        if (level == null || mc.player == null) {
            return;
        }
        Direction facing = menu.blockEntity.getFacing();
        BlockPos origin = menu.blockEntity.getBlockPos();
        for (RelativeSide side : RelativeSide.values()) {
            Direction globalSide = side.getDirection(facing);
            BlockPos neighborPos = origin.relative(globalSide);
            if (!level.isInWorldBounds(neighborPos) || !level.isLoaded(neighborPos)) {
                adjacentBlocks.put(side, ItemStack.EMPTY);
                continue;
            }
            BlockState neighborState = level.getBlockState(neighborPos);
            if (!neighborState.isAir()) {
                try {
                    BlockHitResult hit = new BlockHitResult(
                            Vec3.atCenterOf(neighborPos).relative(globalSide.getOpposite(), 0.5D),
                            globalSide.getOpposite(), neighborPos, false);
                    ItemStack stack = neighborState.getCloneItemStack(hit, level, neighborPos, mc.player);
                    adjacentBlocks.put(side, stack == null ? ItemStack.EMPTY : stack);
                } catch (Exception ignored) {
                    adjacentBlocks.put(side, ItemStack.EMPTY);
                }
            } else {
                adjacentBlocks.put(side, ItemStack.EMPTY);
            }
        }
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        if (!isLargeMachine() && configOpen) {
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 260.0F);
            renderConfigWindow(graphics, mouseX, mouseY);
            graphics.pose().popPose();

            // Render config tooltips strictly above both the floating window and its 3D adjacent block icons
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 450.0F);
            if (overConfigWindow(mouseX, mouseY)) {
                renderConfigTooltip(graphics, mouseX, mouseY);
            } else {
                renderTooltip(graphics, mouseX, mouseY);
            }
            graphics.pose().popPose();
        } else {
            this.renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // External left-side Mekanism ear tabs (drawn behind/flush with the left edge of the main panel)
        if (!isLargeMachine()) {
            boolean hoverConfigTab = !configOpen && inGuiRect(mouseX, mouseY, SIDE_TAB_X + 4, CONFIG_TAB_Y + 4, 18, 18);
            drawLeftSideTab(graphics, x + SIDE_TAB_X, y + CONFIG_TAB_Y, 0xFFFFFFFF, CONFIG_ICON,
                    !configOpen, hoverConfigTab);
        }
        RunTab.draw(graphics, x, y, menu.mode(), !configOpen && RunTab.contains(mouseX - x, mouseY - y));
        renderEnergyInfoTab(graphics, x + SIDE_TAB_X, y + ENERGY_TAB_Y, mouseX, mouseY);

        // Mekanism-style 256x256 panel background with 4px 9-slice borders on all 4 sides
        GuiNineSlice.blitNineSlicedSized(graphics, BASE, x, y, imageWidth, imageHeight, 4, 4, 256, 256, 0, 0, 256, 256);

        // Machine item slot frames
        if (isLargeMachine()) {
            for (int[] slotPos : LARGE_MEMBRANE_SLOTS) {
                int sx = x + slotPos[0];
                int sy = y + slotPos[1];
                graphics.blit(SLOT_NORMAL, sx, sy, 0, 0, 18, 18, 18, 18);
                if (menu.isMembraneLocked()) {
                    graphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x28D96B43);
                    drawOutline(graphics, sx, sy, 18, 18, 0xFFD96B43);
                }
            }
            graphics.blit(SLOT_OUTPUT, x + LARGE_SALT_SLOT_X, y + LARGE_SALT_SLOT_Y, 0, 0, 18, 18, 18, 18);
        } else {
            graphics.blit(SLOT_NORMAL, x + 46, y + 52, 0, 0, 18, 18, 18, 18);
            if (menu.isMembraneLocked()) {
                graphics.fill(x + 47, y + 53, x + 63, y + 69, 0x28D96B43);
                drawOutline(graphics, x + 46, y + 52, 18, 18, 0xFFD96B43);
            }
            graphics.blit(SLOT_OUTPUT, x + 99, y + 52, 0, 0, 18, 18, 18, 18);
        }

        // Player inventory slot backgrounds (rows at y=83..137, 4px gap, hotbar at y=141)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                graphics.blit(SLOT_NORMAL, x + 7 + col * 18, y + 83 + row * 18, 0, 0, 18, 18, 18, 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            graphics.blit(SLOT_NORMAL, x + 7 + col * 18, y + 141, 0, 0, 18, 18, 18, 18);
        }

        // Brine input tank (left) - Mekanism standard 18x60 gauge (16x58 interior)
        renderFluidGauge(graphics, x + GAUGE_X1, y + GAUGE_Y,
                OsmoticGeneratorBlockEntity.getBrineFluid(), menu.getBrineAmount(), menu.getTankCapacity());

        // Water output tank (right) - Mekanism standard 18x60 gauge (16x58 interior)
        renderFluidGauge(graphics, x + GAUGE_X2, y + GAUGE_Y,
                Fluids.WATER, menu.getWaterAmount(), menu.getTankCapacity());

        // Energy buffer (far right, aligned 18x60 gauge)
        renderEnergyGauge(graphics, x + ENERGY_X, y + GAUGE_Y);

        // Progress arrow (Mekanism small right arrow)
        int progress = menu.getProgress();
        int cycleTicks = Math.max(1, menu.getCycleTicks());
        double progressPct = Mth.clamp((double) progress / cycleTicks, 0.0D, 1.0D);
        int arrowX = x + (isLargeMachine() ? LARGE_ARROW_X : ARROW_X);
        int arrowY = y + (isLargeMachine() ? LARGE_ARROW_Y : ARROW_Y);
        graphics.blit(PROGRESS, arrowX, arrowY, 0, 0, ARROW_W, ARROW_H, 28, 24);
        if (progressPct > 0.0D) {
            int progressW = (int) Math.round(progressPct * ARROW_W);
            if (progressW > 0) {
                if (menu.mode() == RunControl.Mode.FINISH_CYCLE) graphics.setColor(1F, 0.8F, 0.3F, 1F);
                graphics.blit(PROGRESS, arrowX, arrowY, 0, 8, progressW, ARROW_H, 28, 24);
                graphics.setColor(1F, 1F, 1F, 1F);
            }
        }

        // Mekanism GuiInnerScreen-style LCD display for live generation rate (click to toggle FE/J)
        int ex = x + EFF_X;
        int ey = y + effY();
        drawInnerScreen(graphics, ex, ey, EFF_W, EFF_H);
        boolean enabled = menu.mode() == RunControl.Mode.ENABLED;
        drawCenteredScaledString(graphics, enabled ? rateDisplayText() : RunTab.label(menu.mode()).getString(),
                ex + 3, ey + 3, EFF_W - 6, enabled ? SCREEN_TEXT_COLOR : 0xFFFFCB75, false);
    }

    private void renderEnergyInfoTab(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        ResourceLocation tabTex = useJoules ? ENERGY_TAB_J : ENERGY_TAB_FE;
        graphics.blit(tabTex, x, y, 0, 0, SIDE_TAB_W, SIDE_TAB_H, SIDE_TAB_W, SIDE_TAB_H);
        if (!configOpen && inGuiRect(mouseX, mouseY, SIDE_TAB_X, ENERGY_TAB_Y, SIDE_TAB_W, SIDE_TAB_H)) {
            graphics.fill(x + 2, y + 2, x + SIDE_TAB_W - 1, y + SIDE_TAB_H - 2, 0x26FFFFFF);
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        int titleX = (this.imageWidth - this.font.width(this.title)) / 2;
        graphics.drawString(this.font, this.title, titleX, this.titleLabelY, LABEL_COLOR, false);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, LABEL_COLOR, false);
    }

    @Override
    protected void renderTooltip(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        if (!configOpen && RunTab.contains(mouseX - leftPos, mouseY - topPos)) {
            RunTab.tooltip(graphics, font, mouseX, mouseY, menu.mode(), menu.getCycleTicks() - menu.getProgress());
            return;
        }
        int relX = mouseX - this.leftPos;
        int relY = mouseY - this.topPos;

        if (!isLargeMachine() && !configOpen && inGuiRect(mouseX, mouseY, SIDE_TAB_X + 4, CONFIG_TAB_Y + 4, 18, 18)) {
            graphics.renderTooltip(this.font, Component.translatable("gui.mekmg.side_config"), mouseX, mouseY);
            return;
        }
        if (inGuiRect(mouseX, mouseY, SIDE_TAB_X, ENERGY_TAB_Y, SIDE_TAB_W, SIDE_TAB_H)) {
            renderEnergyInfoTooltip(graphics, mouseX, mouseY);
            return;
        }
        if (inGauge(relX, relY, GAUGE_X1, GAUGE_Y)) {
            renderTankTooltip(graphics, brineName(), menu.getBrineAmount(), menu.getTankCapacity(), mouseX, mouseY);
            return;
        }
        if (inGauge(relX, relY, GAUGE_X2, GAUGE_Y)) {
            renderTankTooltip(graphics, Fluids.WATER.getFluidType().getDescription(),
                    menu.getWaterAmount(), menu.getTankCapacity(), mouseX, mouseY);
            return;
        }
        if (inGauge(relX, relY, ENERGY_X, GAUGE_Y)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.mekmg.energy"));
            String unit = useJoules ? "J" : "FE";
            lines.add(Component.literal(formatEnergy(menu.getEnergy()) + " " + unit + " / "
                    + formatEnergy(menu.getEnergyCapacity()) + " " + unit).withStyle(ChatFormatting.GRAY));
            graphics.renderTooltip(this.font, lines, Optional.empty(), mouseX, mouseY);
            return;
        }
        if (inGuiRect(mouseX, mouseY, EFF_X, effY(), EFF_W, EFF_H)) {
            renderEnergyInfoTooltip(graphics, mouseX, mouseY);
            return;
        }
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot != null
                && this.hoveredSlot.index < menu.blockEntity.getMembraneSlotCount()
                && this.hoveredSlot.hasItem() && menu.isMembraneLocked()) {
            List<Component> lines = new ArrayList<>(this.getTooltipFromContainerItem(this.hoveredSlot.getItem()));
            lines.add(Component.translatable("gui.mekmg.membrane_locked").withStyle(ChatFormatting.GOLD));
            graphics.renderTooltip(this.font, lines, this.hoveredSlot.getItem().getTooltipImage(), mouseX, mouseY);
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    private void renderEnergyInfoTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        String unit = useJoules ? "J" : "FE";
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.mekmg.generation").append(": ")
                .append(Component.literal(formatEnergy(menu.getGenerationFe()) + " " + unit + "/t")
                        .withStyle(ChatFormatting.AQUA)));
        lines.add(Component.translatable("gui.mekmg.stored").append(": ")
                .append(Component.literal(formatEnergy(menu.getEnergy()) + " / "
                        + formatEnergy(menu.getEnergyCapacity()) + " " + unit).withStyle(ChatFormatting.GRAY)));
        lines.add(Component.translatable("gui.mekmg.unit_toggle_hint", useJoules ? "FE" : "J")
                .withStyle(ChatFormatting.DARK_GRAY));
        graphics.renderTooltip(this.font, lines, Optional.empty(), mouseX, mouseY);
    }

    private boolean overConfigWindow(double mouseX, double mouseY) {
        if (!configOpen) {
            return false;
        }
        if (inGuiRect(mouseX, mouseY, winX, winY, WIN_W, WIN_H)) {
            return true;
        }
        for (int i = 0; i < TYPE_TAB_ICONS.length; i++) {
            if (inGuiRect(mouseX, mouseY, winX + TYPE_TAB_OFFSET_X, winY + TYPE_TAB_START_Y + i * TYPE_TAB_STEP_Y,
                    SIDE_TAB_W, SIDE_TAB_H)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        // Like GuiMekanism, exclude covered slots from both mouse targeting and keyboard shortcuts.
        return !overConfigWindow(mouseX, mouseY) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        return !RunTab.contains(mouseX - left, mouseY - top) && !overConfigWindow(mouseX, mouseY) && super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!configOpen && RunTab.click(menu, mouseX - leftPos, mouseY - topPos, button, true)) return true;
        if (overConfigWindow(mouseX, mouseY)) {
            windowClickButton = button;
            if (button == 0) {
                for (int i = 0; i < 3; i++) {
                    int tabRelX = winX + TYPE_TAB_OFFSET_X + 4;
                    int tabRelY = winY + TYPE_TAB_START_Y + i * TYPE_TAB_STEP_Y + 4;
                    if (inGuiRect(mouseX, mouseY, tabRelX, tabRelY, 18, 18)) {
                        if (selectedType != i) {
                            selectedType = i;
                            playClickSound();
                        }
                        return true;
                    }
                }
            }

            if (inGuiRect(mouseX, mouseY, winX, winY, WIN_W, WIN_H)) {
                if (button == 0 && inGuiRect(mouseX, mouseY, winX + CLOSE_X, winY + CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE)) {
                    configOpen = false;
                    dragging = false;
                    playClickSound();
                    return true;
                }
                if (button == 0 && inGuiRect(mouseX, mouseY, winX + CLEAR_BTN_X, winY + CLEAR_BTN_Y, CLEAR_BTN_SIZE, CLEAR_BTN_SIZE)) {
                    clearAllSidesForSelectedType();
                    playClickSound();
                    return true;
                }
                if (button == 0 || button == 1) {
                    for (SideButtonDef def : SIDE_BUTTONS) {
                        if (inGuiRect(mouseX, mouseY, winX + def.x, winY + def.y, SIDE_BTN_SIZE, SIDE_BTN_SIZE)) {
                            if (button == 0 && Screen.hasShiftDown()) {
                                clearSide(def.side);
                            } else {
                                cycleSide(def.side, button == 1);
                            }
                            playClickSound();
                            return true;
                        }
                    }
                }
                if (button == 0 && mouseY < this.topPos + winY + 18) {
                    dragging = true;
                    dragOffsetX = mouseX - (this.leftPos + winX);
                    dragOffsetY = mouseY - (this.topPos + winY);
                }
                return true;
            }
            return true;
        }

        if ((button == 0 || button == 1)
                && (inGuiRect(mouseX, mouseY, SIDE_TAB_X, ENERGY_TAB_Y, SIDE_TAB_W, SIDE_TAB_H)
                || inGuiRect(mouseX, mouseY, EFF_X, effY(), EFF_W, EFF_H))) {
            useJoules = !useJoules;
            windowClickButton = button;
            playClickSound();
            return true;
        }
        if (button == 0 && !isLargeMachine()
                && inGuiRect(mouseX, mouseY, SIDE_TAB_X + 4, CONFIG_TAB_Y + 4, 18, 18)) {
            windowClickButton = button;
            if (configOpen) {
                return true;
            }
            refreshAdjacentBlocks();
            ensureConfigWindowOnScreen();
            configOpen = true;
            hoveredSlot = null;
            playClickSound();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!isLargeMachine() && configOpen && dragging && button == 0) {
            int rawScreenX = (int) Math.round(mouseX - dragOffsetX);
            int rawScreenY = (int) Math.round(mouseY - dragOffsetY);
            int minScreenX = Math.min(26, Math.max(0, this.width - WIN_W));
            int maxScreenX = Math.max(minScreenX, this.width - WIN_W);
            int maxScreenY = Math.max(0, this.height - WIN_H);
            winX = Mth.clamp(rawScreenX, minScreenX, maxScreenX) - this.leftPos;
            winY = Mth.clamp(rawScreenY, 0, maxScreenY) - this.topPos;
            return true;
        }
        return button == windowClickButton || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == windowClickButton) {
            windowClickButton = -1;
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!isLargeMachine() && configOpen && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            configOpen = false;
            dragging = false;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void ensureConfigWindowOnScreen() {
        int screenX = this.leftPos + winX;
        int screenY = this.topPos + winY;
        if (screenX < 26 || screenX + WIN_W > this.width - 4 || screenY < 4 || screenY + WIN_H > this.height - 4) {
            int preferredX = Mth.clamp(this.leftPos + (this.imageWidth - WIN_W) / 2,
                    26, Math.max(26, this.width - WIN_W - 4));
            int preferredY = Mth.clamp(this.topPos + 15, 4, Math.max(4, this.height - WIN_H - 4));
            winX = preferredX - this.leftPos;
            winY = preferredY - this.topPos;
        }
    }

    private void renderConfigWindow(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = this.leftPos + winX;
        int y = this.topPos + winY;

        // 1. Mekanism GuiWindow soft drop shadow (shadow.png at 75% alpha)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1.0F, 1.0F, 1.0F, 0.75F);
        GuiNineSlice.blitNineSlicedSized(graphics, SHADOW, x - 3, y - 3, WIN_W + 6, WIN_H + 6, 4, 4, 256, 256, 0, 0, 256, 256);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 2. External left-side GuiConfigTypeTab ear tabs (tinted with Mekanism SpecialColors)
        for (int i = 0; i < 3; i++) {
            int tabX = x + TYPE_TAB_OFFSET_X;
            int tabY = y + TYPE_TAB_START_Y + i * TYPE_TAB_STEP_Y;
            boolean active = selectedType != i;
            boolean hovered = active && inGuiRect(mouseX, mouseY,
                    winX + TYPE_TAB_OFFSET_X + 4, winY + TYPE_TAB_START_Y + i * TYPE_TAB_STEP_Y + 4, 18, 18);
            drawLeftSideTab(graphics, tabX, tabY, TYPE_TAB_COLORS[i], TYPE_TAB_ICONS[i], active, hovered);
        }

        // 3. Mekanism base.png 4px 9-slice floating window background
        GuiNineSlice.blitNineSlicedSized(graphics, BASE, x, y, WIN_W, WIN_H, 4, 4, 256, 256, 0, 0, 256, 256);

        // 4. Close button at top-left (exact Mekanism GuiCloseButton: 8x8 at (6, 6))
        boolean hoverClose = inGuiRect(mouseX, mouseY, winX + CLOSE_X, winY + CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE);
        drawMekButton(graphics, x + CLOSE_X, y + CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, true, hoverClose);
        graphics.blit(CLOSE_ICON, x + CLOSE_X, y + CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, 0, 0, 12, 12, 12, 12);

        // 5. Window title centered at y + 6 (Mekanism dark gray text, no shadow)
        Component titleComp = Component.translatable("gui.mekmg.side_config");
        graphics.drawString(this.font, titleComp, x + (WIN_W - this.font.width(titleComp)) / 2, y + 6, LABEL_COLOR, false);

        // 6. Center Mekanism GuiInnerScreen showing the selected transmission type
        drawInnerScreen(graphics, x + TYPE_SCREEN_X, y + TYPE_SCREEN_Y, TYPE_SCREEN_W, TYPE_SCREEN_H);
        Component typeLabel = Component.translatable(typeLangKey(selectedType));
        drawCenteredScaledString(graphics, typeLabel.getString(),
                x + TYPE_SCREEN_X + 3, y + TYPE_SCREEN_Y + 2, TYPE_SCREEN_W - 6, SCREEN_TEXT_COLOR, false);

        // 7. Cross-layout 6 SideDataButtons (22x22 Mekanism button.png tinted by SideMode + adjacent block icon)
        OsmoticGeneratorBlockEntity.CapabilityType type = OsmoticGeneratorBlockEntity.CapabilityType.values()[selectedType];
        for (SideButtonDef def : SIDE_BUTTONS) {
            int bx = x + def.x;
            int by = y + def.y;
            OsmoticGeneratorBlockEntity.SideMode mode = menu.blockEntity.getSideMode(def.side, type);
            boolean hovered = inGuiRect(mouseX, mouseY, winX + def.x, winY + def.y, SIDE_BTN_SIZE, SIDE_BTN_SIZE);

            applyModeButtonTint(graphics, mode);
            drawMekButton(graphics, bx, by, SIDE_BTN_SIZE, SIDE_BTN_SIZE, true, hovered);
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);

            ItemStack neighborStack = adjacentBlocks.getOrDefault(def.side, ItemStack.EMPTY);
            if (!neighborStack.isEmpty()) {
                graphics.renderItem(neighborStack, bx + 3, by + 3);
            } else {
                Component shortLabel = Component.translatable(sideShortLangKey(def.side));
                int labelX = bx + (SIDE_BTN_SIZE - this.font.width(shortLabel)) / 2;
                int labelY = by + (SIDE_BTN_SIZE - 8) / 2;
                graphics.drawString(this.font, shortLabel, labelX, labelY, 0xFFFFFFFF, true);
            }
        }

        // 8. Clear-all-sides button at bottom-right (exact Mekanism position: 14x14 at (136, 95))
        boolean hoverClear = inGuiRect(mouseX, mouseY, winX + CLEAR_BTN_X, winY + CLEAR_BTN_Y, CLEAR_BTN_SIZE, CLEAR_BTN_SIZE);
        drawMekButton(graphics, x + CLEAR_BTN_X, y + CLEAR_BTN_Y, CLEAR_BTN_SIZE, CLEAR_BTN_SIZE, true, hoverClear);
        graphics.blit(CLEAR_SIDES_ICON, x + CLEAR_BTN_X, y + CLEAR_BTN_Y, 0, 0,
                CLEAR_BTN_SIZE, CLEAR_BTN_SIZE, CLEAR_BTN_SIZE, CLEAR_BTN_SIZE);

        // 9. Bottom hint line (centered, Mekanism subheading gray)
        Component hint = Component.translatable("gui.mekmg.side_hint");
        drawCenteredScaledString(graphics, hint.getString(), x + 6, y + WIN_H - 14, WIN_W - 12, 0xFF5A5A5A, false);
    }

    private void renderConfigTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (inGuiRect(mouseX, mouseY, winX + CLOSE_X, winY + CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE)) {
            graphics.renderTooltip(this.font, Component.translatable("gui.mekmg.close"), mouseX, mouseY);
            return;
        }
        if (inGuiRect(mouseX, mouseY, winX + CLEAR_BTN_X, winY + CLEAR_BTN_Y, CLEAR_BTN_SIZE, CLEAR_BTN_SIZE)) {
            graphics.renderTooltip(this.font, Component.translatable("gui.mekmg.clear_sides"), mouseX, mouseY);
            return;
        }
        for (int i = 0; i < 3; i++) {
            int tabRelX = winX + TYPE_TAB_OFFSET_X + 4;
            int tabRelY = winY + TYPE_TAB_START_Y + i * TYPE_TAB_STEP_Y + 4;
            if (inGuiRect(mouseX, mouseY, tabRelX, tabRelY, 18, 18)) {
                graphics.renderTooltip(this.font, Component.translatable(typeLangKey(i)), mouseX, mouseY);
                return;
            }
        }
        OsmoticGeneratorBlockEntity.CapabilityType type = OsmoticGeneratorBlockEntity.CapabilityType.values()[selectedType];
        for (SideButtonDef def : SIDE_BUTTONS) {
            if (inGuiRect(mouseX, mouseY, winX + def.x, winY + def.y, SIDE_BTN_SIZE, SIDE_BTN_SIZE)) {
                OsmoticGeneratorBlockEntity.SideMode mode = menu.blockEntity.getSideMode(def.side, type);
                List<Component> lines = new ArrayList<>();
                lines.add(Component.translatable(sideLangKey(def.side)));
                lines.add(Component.translatable(modeLangKey(mode)).withStyle(modeChatColor(mode)));
                ItemStack neighbor = adjacentBlocks.getOrDefault(def.side, ItemStack.EMPTY);
                if (!neighbor.isEmpty()) {
                    lines.add(neighbor.getHoverName().copy().withStyle(ChatFormatting.GRAY));
                }
                lines.add(Component.translatable("gui.mekmg.side_hint").withStyle(ChatFormatting.DARK_GRAY));
                graphics.renderTooltip(this.font, lines, Optional.empty(), mouseX, mouseY);
                return;
            }
        }
    }

    private void drawLeftSideTab(GuiGraphics graphics, int x, int y, int holderColor,
                                 ResourceLocation icon, boolean active, boolean hovered) {
        float r = ((holderColor >> 16) & 0xFF) / 255.0F;
        float g = ((holderColor >> 8) & 0xFF) / 255.0F;
        float b = (holderColor & 0xFF) / 255.0F;
        graphics.setColor(r, g, b, 1.0F);
        GuiNineSlice.blitNineSlicedSized(graphics, HOLDER_LEFT, x, y, SIDE_TAB_W, SIDE_TAB_H, 4, 4, 26, 9, 0, 0, 26, 9);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        int btnX = x + 5;
        int btnY = y + 4;
        drawMekButton(graphics, btnX, btnY, 18, 18, active, hovered);
        graphics.blit(icon, btnX, btnY, 0, 0, 18, 18, 18, 18);
    }

    private static void drawMekButton(GuiGraphics graphics, int x, int y, int w, int h, boolean active, boolean hovered) {
        int stateIndex = !active ? 0 : (hovered ? 2 : 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        GuiNineSlice.blitNineSlicedSized(graphics, MEK_BUTTON, x, y, w, h, 20, 4, 200, 20, 0, stateIndex * 20, 200, 60);
    }

    private static void drawInnerScreen(GuiGraphics graphics, int x, int y, int w, int h) {
        GuiNineSlice.blitNineSlicedSized(graphics, INNER_SCREEN, x, y, w, h, 32, 32, 256, 256, 0, 0, 256, 256);
    }

    private static void applyModeButtonTint(GuiGraphics graphics, OsmoticGeneratorBlockEntity.SideMode mode) {
        switch (mode) {
            case INPUT -> graphics.setColor(1.0F, 0.48F, 0.48F, 1.0F);
            case OUTPUT -> graphics.setColor(0.50F, 0.74F, 1.0F, 1.0F);
            case NONE -> graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void playClickSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private void cycleSide(RelativeSide side, boolean reverse) {
        OsmoticGeneratorBlockEntity be = menu.blockEntity;
        OsmoticGeneratorBlockEntity.CapabilityType type = OsmoticGeneratorBlockEntity.CapabilityType.values()[selectedType];
        OsmoticGeneratorBlockEntity.SideMode current = be.getSideMode(side, type);
        OsmoticGeneratorBlockEntity.SideMode next = nextMode(type, current, reverse);
        be.setSideMode(side, type, next);
        PacketDistributor.sendToServer(new PacketSideConfig(be.getBlockPos(), side, type, next));
    }

    private void clearSide(RelativeSide side) {
        OsmoticGeneratorBlockEntity be = menu.blockEntity;
        OsmoticGeneratorBlockEntity.CapabilityType type = OsmoticGeneratorBlockEntity.CapabilityType.values()[selectedType];
        if (be.getSideMode(side, type) != OsmoticGeneratorBlockEntity.SideMode.NONE) {
            be.setSideMode(side, type, OsmoticGeneratorBlockEntity.SideMode.NONE);
            PacketDistributor.sendToServer(new PacketSideConfig(be.getBlockPos(), side, type, OsmoticGeneratorBlockEntity.SideMode.NONE));
        }
    }

    private void clearAllSidesForSelectedType() {
        for (RelativeSide side : RelativeSide.values()) {
            clearSide(side);
        }
    }

    private static OsmoticGeneratorBlockEntity.SideMode nextMode(OsmoticGeneratorBlockEntity.CapabilityType type,
                                                                 OsmoticGeneratorBlockEntity.SideMode current,
                                                                 boolean reverse) {
        if (type == OsmoticGeneratorBlockEntity.CapabilityType.ENERGY
                || type == OsmoticGeneratorBlockEntity.CapabilityType.ITEM) {
            // Energy and items are output-only: toggle NONE <-> OUTPUT
            return current == OsmoticGeneratorBlockEntity.SideMode.OUTPUT
                    ? OsmoticGeneratorBlockEntity.SideMode.NONE
                    : OsmoticGeneratorBlockEntity.SideMode.OUTPUT;
        }
        OsmoticGeneratorBlockEntity.SideMode[] values = OsmoticGeneratorBlockEntity.SideMode.values();
        int delta = reverse ? values.length - 1 : 1;
        return values[(current.ordinal() + delta) % values.length];
    }

    private String rateDisplayText() {
        return rateCompact(menu.getGenerationFe()) + " " + (useJoules ? "J" : "FE") + "/t";
    }

    /** Compact display value for the LCD generation rate readout. */
    private String rateCompact(long fe) {
        long value = useJoules ? fe * 5L / 2L : fe;
        if (value >= 1_000_000_000L) {
            return formatCompactUnit(value, 100_000_000L, "G");
        }
        if (value >= 1_000_000L) {
            return formatCompactUnit(value, 100_000L, "M");
        }
        if (value >= 10_000L) {
            return formatCompactUnit(value, 100L, "k");
        }
        return Long.toString(value);
    }

    private static String formatCompactUnit(long value, long tenthDivisor, String suffix) {
        long tenths = value / tenthDivisor;
        long whole = tenths / 10L;
        long frac = tenths % 10L;
        return frac == 0L ? whole + suffix : whole + "." + frac + suffix;
    }

    /** Full value with thousands separators for tooltips (uses long to avoid overflow when converting FE -> J). */
    private String formatEnergy(long fe) {
        long value = useJoules ? fe * 5L / 2L : fe;
        return String.format("%,d", value);
    }

    private boolean isLargeMachine() {
        return menu.blockEntity.tier == OsmoticGeneratorTier.LARGE;
    }

    private int effY() {
        return isLargeMachine() ? LARGE_EFF_Y : EFF_Y;
    }

    private boolean inGuiRect(double mouseX, double mouseY, int relX, int relY, int w, int h) {
        return mouseX >= this.leftPos + relX && mouseX < this.leftPos + relX + w
                && mouseY >= this.topPos + relY && mouseY < this.topPos + relY + h;
    }

    private static boolean inGauge(int relX, int relY, int gaugeX, int gaugeY) {
        return relX >= gaugeX && relX < gaugeX + GAUGE_W && relY >= gaugeY && relY < gaugeY + GAUGE_H;
    }

    private void renderFluidGauge(GuiGraphics graphics, int x, int y, Fluid fluid, int amount, int capacity) {
        // 18x60 frame (5x5 texture with 2px slices -> 1px recessed 3D border + #787878 interior)
        drawNineSliced(graphics, GAUGE_FRAME, x, y, GAUGE_W, GAUGE_H, 2, 5, 5);

        int innerW = GAUGE_W - 2;
        int innerH = GAUGE_H - 2;
        int fillH = capacity > 0 ? Mth.clamp((int) ((long) amount * innerH / capacity), 0, innerH) : 0;
        if (fillH > 0 && fluid != null && fluid != Fluids.EMPTY) {
            IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid.defaultFluidState());
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ext.getStillTexture());
            if (sprite != null) {
                int tint = ext.getTintColor();
                float r = ((tint >> 16) & 0xFF) / 255.0F;
                float g = ((tint >> 8) & 0xFF) / 255.0F;
                float b = (tint & 0xFF) / 255.0F;
                int alphaByte = (tint >>> 24) & 0xFF;
                float a = alphaByte == 0 ? 1.0F : alphaByte / 255.0F;
                drawTiledSpriteUp(graphics, x + 1, y + 1 + innerH, innerW, fillH, sprite, r, g, b, a);
            }
        }

        // Standard 16x58 glass tick overlay aligned strictly inside the 1px outer frame
        graphics.blit(GAUGE_OVERLAY, x + 1, y + 1, 0, 0, innerW, innerH, 16, 58);
    }

    private void renderEnergyGauge(GuiGraphics graphics, int x, int y) {
        // 18x60 power bar frame (5x5 bar/base.png with 2px slices)
        drawNineSliced(graphics, BAR_BASE, x, y, GAUGE_W, GAUGE_H, 2, 5, 5);

        int innerW = GAUGE_W - 2;
        int innerH = GAUGE_H - 2;
        graphics.fill(x + 1, y + 1, x + 1 + innerW, y + 1 + innerH, 0xFF000000);

        int energy = menu.getEnergy();
        int energyCapacity = menu.getEnergyCapacity();
        int fillH = energyCapacity > 0 ? Mth.clamp((int) ((long) energy * innerH / energyCapacity), 0, innerH) : 0;
        if (fillH > 0) {
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ENERGY_FILL);
            if (sprite != null) {
                drawTiledSpriteUp(graphics, x + 1, y + 1 + innerH, innerW, fillH, sprite, 1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        // Glass tick overlay aligned strictly inside the 1px outer frame
        graphics.blit(GAUGE_OVERLAY, x + 1, y + 1, 0, 0, innerW, innerH, 16, 58);
    }

    private static void drawNineSliced(GuiGraphics graphics, ResourceLocation tex,
                                       int x, int y, int w, int h, int s, int texW, int texH) {
        int innerW = w - 2 * s;
        int innerH = h - 2 * s;
        int srcInnerW = texW - 2 * s;
        int srcInnerH = texH - 2 * s;

        graphics.blit(tex, x, y, 0, 0, s, s, texW, texH);
        graphics.blit(tex, x + w - s, y, texW - s, 0, s, s, texW, texH);
        graphics.blit(tex, x, y + h - s, 0, texH - s, s, s, texW, texH);
        graphics.blit(tex, x + w - s, y + h - s, texW - s, texH - s, s, s, texW, texH);

        if (innerW > 0 && srcInnerW > 0) {
            graphics.blit(tex, x + s, y, innerW, s, s, 0, srcInnerW, s, texW, texH);
            graphics.blit(tex, x + s, y + h - s, innerW, s, s, texH - s, srcInnerW, s, texW, texH);
        }
        if (innerH > 0 && srcInnerH > 0) {
            graphics.blit(tex, x, y + s, s, innerH, 0, s, s, srcInnerH, texW, texH);
            graphics.blit(tex, x + w - s, y + s, s, innerH, texW - s, s, s, srcInnerH, texW, texH);
        }
        if (innerW > 0 && innerH > 0 && srcInnerW > 0 && srcInnerH > 0) {
            graphics.blit(tex, x + s, y + s, innerW, innerH, s, s, srcInnerW, srcInnerH, texW, texH);
        }
    }

    /**
     * Tiles a 16x16 atlas sprite from the bottom upward without vertical stretching (matching Mekanism's GuiUtils.drawTiledSprite).
     */
    private static void drawTiledSpriteUp(GuiGraphics graphics, int x, int bottomY, int width, int fillHeight,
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

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        Matrix4f matrix = graphics.pose().last().pose();

        int remaining = fillHeight;
        int currentBottom = bottomY;
        while (remaining > 0) {
            int drawH = Math.min(16, remaining);
            int drawTop = currentBottom - drawH;
            float vTop = v1 - (v1 - v0) * (drawH / 16.0F);

            buffer.addVertex(matrix, x, currentBottom, 0.0F).setUv(u0, v1);
            buffer.addVertex(matrix, x + width, currentBottom, 0.0F).setUv(u1, v1);
            buffer.addVertex(matrix, x + width, drawTop, 0.0F).setUv(u1, vTop);
            buffer.addVertex(matrix, x, drawTop, 0.0F).setUv(u0, vTop);

            currentBottom -= drawH;
            remaining -= drawH;
        }

        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawCenteredScaledString(GuiGraphics graphics, String text, int x, int y,
                                          int maxWidth, int color, boolean shadow) {
        int width = this.font.width(text);
        if (maxWidth <= 0) {
            return;
        }
        if (width <= maxWidth) {
            graphics.drawString(this.font, text, x + (maxWidth - width) / 2, y, color, shadow);
            return;
        }
        float scale = (float) maxWidth / (float) width;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y + (8.0F * (1.0F - scale)) / 2.0F, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, text, 0, 0, color, shadow);
        graphics.pose().popPose();
    }

    private static void drawOutline(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y + 1, x + 1, y + h - 1, color);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private void renderTankTooltip(GuiGraphics graphics, Component fluidName, int amount, int capacity,
                                   int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (amount > 0) {
            lines.add(fluidName);
            lines.add(Component.literal(String.format("%,d mB / %,d mB", amount, capacity))
                    .withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("gui.mekmg.empty"));
            lines.add(Component.literal(String.format("0 mB / %,d mB", capacity))
                    .withStyle(ChatFormatting.GRAY));
        }
        graphics.renderTooltip(this.font, lines, Optional.empty(), mouseX, mouseY);
    }

    private static Component brineName() {
        Fluid brine = OsmoticGeneratorBlockEntity.getBrineFluid();
        return brine != null && brine != Fluids.EMPTY
                ? brine.getFluidType().getDescription()
                : Component.translatable("block.mekanism.brine");
    }

    private static String typeLangKey(int type) {
        return switch (type) {
            case 0 -> "gui.mekmg.type.energy";
            case 1 -> "gui.mekmg.type.fluid";
            default -> "gui.mekmg.type.item";
        };
    }

    private static String sideLangKey(RelativeSide side) {
        return switch (side) {
            case FRONT -> "gui.mekmg.side.front";
            case BACK -> "gui.mekmg.side.back";
            case LEFT -> "gui.mekmg.side.left";
            case RIGHT -> "gui.mekmg.side.right";
            case TOP -> "gui.mekmg.side.top";
            case BOTTOM -> "gui.mekmg.side.bottom";
        };
    }

    private static String sideShortLangKey(RelativeSide side) {
        return switch (side) {
            case FRONT -> "gui.mekmg.side.short.front";
            case BACK -> "gui.mekmg.side.short.back";
            case LEFT -> "gui.mekmg.side.short.left";
            case RIGHT -> "gui.mekmg.side.short.right";
            case TOP -> "gui.mekmg.side.short.top";
            case BOTTOM -> "gui.mekmg.side.short.bottom";
        };
    }

    private static String modeLangKey(OsmoticGeneratorBlockEntity.SideMode mode) {
        return switch (mode) {
            case NONE -> "gui.mekmg.mode.none";
            case INPUT -> "gui.mekmg.mode.input";
            case OUTPUT -> "gui.mekmg.mode.output";
        };
    }

    private static ChatFormatting modeChatColor(OsmoticGeneratorBlockEntity.SideMode mode) {
        return switch (mode) {
            case NONE -> ChatFormatting.GRAY;
            case INPUT -> ChatFormatting.RED;
            case OUTPUT -> ChatFormatting.AQUA;
        };
    }

    private record SideButtonDef(RelativeSide side, int x, int y) {
    }
}
