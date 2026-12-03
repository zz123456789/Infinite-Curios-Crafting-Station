package dev.infinitecurios.station;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ItemCombinerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class StationScreen extends ItemCombinerScreen<StationMenu> {
    private static final ResourceLocation PANEL = new ResourceLocation("minecraft",
            "textures/gui/container/legacy_smithing.png");
    private static final int TOP_EDGE = 4;
    private static final int ERROR_X = 99;
    private static final int ERROR_Y = StationMenu.WORK_ROW_Y - 2;
    private static final int ERROR_WIDTH = 28;
    private static final int ERROR_HEIGHT = 21;

    public StationScreen(StationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, PANEL);
        imageHeight -= StationMenu.HEADER_TRIM;
        inventoryLabelY -= StationMenu.HEADER_TRIM;
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // Join the vanilla top bevel to the working area at its original pixel scale.
        graphics.blit(PANEL, leftPos, topPos, 0, 0, imageWidth, TOP_EDGE);
        graphics.blit(PANEL, leftPos, topPos + TOP_EDGE, 0, TOP_EDGE + StationMenu.HEADER_TRIM,
                imageWidth, imageHeight - TOP_EDGE);
        // Both inputs accept curios. Copy the plain left slot over the smithing ingot silhouette.
        graphics.blit(PANEL, leftPos + 75, topPos + StationMenu.WORK_ROW_Y - 1, 26, 46, 18, 18);
        renderErrorIcon(graphics, leftPos, topPos);
    }

    @Override
    protected void renderErrorIcon(GuiGraphics graphics, int left, int top) {
        if (menu.getSlot(0).hasItem() && menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem()) {
            graphics.blit(PANEL, left + ERROR_X, top + ERROR_Y, imageWidth, 0, ERROR_WIDTH, ERROR_HEIGHT);
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (menu.isSyncLimitReached() && isHovering(ERROR_X, ERROR_Y, ERROR_WIDTH, ERROR_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("tooltip.infinitecurios.sync_limit"), mouseX, mouseY);
        }
    }
}
