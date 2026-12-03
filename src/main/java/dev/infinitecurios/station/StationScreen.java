package dev.infinitecurios.station;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ItemCombinerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class StationScreen extends ItemCombinerScreen<StationMenu> {
    private static final ResourceLocation PANEL = new ResourceLocation("minecraft",
            "textures/gui/container/legacy_smithing.png");

    public StationScreen(StationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, PANEL);
        titleLabelY = 17;
    }

    @Override
    protected void subInit() {
        titleLabelX = (imageWidth - font.width(title)) / 2;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        // Use the plain parts of the same vanilla panel for the title and second curio slot.
        graphics.blit(PANEL, leftPos + 4, topPos + 4, 52, 4, 47, 35);
        graphics.blit(PANEL, leftPos + 75, topPos + 46, 26, 46, 18, 18);
    }

    @Override
    protected void renderErrorIcon(GuiGraphics graphics, int left, int top) {
        if (menu.getSlot(0).hasItem() && menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem()) {
            graphics.blit(PANEL, left + 99, top + 45, imageWidth, 0, 28, 21);
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (menu.isSyncLimitReached() && isHovering(99, 45, 28, 21, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("tooltip.infinitecurios.sync_limit"), mouseX, mouseY);
        }
    }
}
