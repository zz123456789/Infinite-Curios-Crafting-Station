package dev.infinitecurios.client;

import com.mojang.datafixers.util.Either;
import dev.infinitecurios.compat.iron.InscriptionBookSlot;
import dev.infinitecurios.fusion.FusionData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = "infinitecurios", value = Dist.CLIENT)
public final class FusionTooltips {
    private static Screen screen;
    private static Object subject;
    private static boolean visible;
    private static int page;
    private static int pageCount;
    private static int mouseX;
    private static int mouseY;

    private FusionTooltips() { }

    @SubscribeEvent
    public static void inscriptionHint(ItemTooltipEvent event) {
        if (Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> container
                && container.getSlotUnderMouse() instanceof InscriptionBookSlot slot && slot.multipleBooks
                && event.getItemStack() == slot.getItem()) {
            event.getToolTip().add(Component.translatable("tooltip.infinitecurios.switch_spellbook").withStyle(ChatFormatting.GRAY));
        }
    }

    @SubscribeEvent
    public static void beforeFrame(ScreenEvent.Render.Pre event) {
        if (screen != event.getScreen() || !visible) subject = null;
        screen = event.getScreen();
        mouseX = event.getMouseX();
        mouseY = event.getMouseY();
        visible = false;
    }

    @SubscribeEvent
    public static void onClose(ScreenEvent.Closing event) {
        screen = null;
        subject = null;
        visible = false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void showPage(RenderTooltipEvent.Pre event) {
        ItemStack fused = event.getItemStack();
        if (!FusionData.isFused(fused)) return;
        List<ItemStack> parts = FusionData.components(fused);
        if (parts.isEmpty()) return;

        Object hovered = screen instanceof AbstractContainerScreen<?> container && container.getSlotUnderMouse() != null
                ? container.getSlotUnderMouse() : fused;
        pageCount = parts.size();
        page = hovered == subject ? Math.min(page, pageCount - 1) : 0;
        subject = hovered;
        visible = true;
        ItemStack left = parts.get(0);
        ItemStack selected = parts.get(page);
        if (FusionData.isFused(left) || FusionData.isFused(selected)) return;

        Minecraft minecraft = Minecraft.getInstance();
        List<Component> lines = Screen.getTooltipFromItem(minecraft, selected);
        MutableComponent title = Component.empty().append(fused.getHoverName()).withStyle(left.getRarity().getStyleModifier());
        if (fused.hasCustomHoverName()) title.withStyle(ChatFormatting.ITALIC);

        List<Either<FormattedText, TooltipComponent>> elements = new ArrayList<>();
        elements.add(Either.left(title));
        if (!lines.isEmpty()) elements.add(Either.left(lines.get(0)));
        selected.getTooltipImage().ifPresent(image -> elements.add(Either.right(image)));
        for (int i = 1; i < lines.size(); i++) elements.add(Either.left(lines.get(i)));
        elements.add(Either.left(Component.translatable("tooltip.infinitecurios.page", page + 1, pageCount)
                .withStyle(ChatFormatting.GRAY)));
        event.setCanceled(true);
        // The leftmost original is the Forge style context for font, border, background and wrapping.
        event.getGraphics().renderComponentTooltipFromElements(minecraft.font, elements, event.getX(), event.getY(), left);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(ScreenEvent.MouseScrolled.Pre event) {
        if (!visible || screen != event.getScreen() || pageCount < 2 || event.getScrollDelta() == 0) return;
        if (screen instanceof AbstractContainerScreen<?> container && subject instanceof Slot slot) {
            double x = event.getMouseX() - container.getGuiLeft() - slot.x;
            double y = event.getMouseY() - container.getGuiTop() - slot.y;
            if (x < -1 || x >= 17 || y < -1 || y >= 17 || !FusionData.isFused(slot.getItem())) return;
        } else if (Math.abs(event.getMouseX() - mouseX) > 2 || Math.abs(event.getMouseY() - mouseY) > 2) {
            return;
        }
        int direction = event.getScrollDelta() < 0 ? 1 : -1;
        page = Math.floorMod(page + direction, pageCount);
        event.setCanceled(true);
    }
}
