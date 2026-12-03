package dev.icc.verification.booksession;

import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.gui.inscription_table.InscriptionTableMenu;
import io.redspace.ironsspellbooks.network.casting.QuickCastPacket;
import io.redspace.ironsspellbooks.setup.PacketDistributor;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

@Mod.EventBusSubscriber(modid="icc_book_session", value=Dist.CLIENT)
public final class BookClient {
    private static int stage, elapsed, idx, frames;
    private static boolean tooltip;
    private static boolean connecting;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || stage >= 5) return;
        var mc = Minecraft.getInstance();
        try {
            if (++elapsed > 3000 || Files.exists(BookSession.signals.resolve("failed"))) throw new AssertionError("Timeout or server failure at " + stage);
            if (mc.getOverlay() != null) return;
            if (mc.player == null || mc.gameMode == null) {
                if (elapsed % 100 == 0 && mc.screen != null) {
                    System.out.println("BOOK_SESSION waiting screen=" + mc.screen.getClass().getName() + " title=" + mc.screen.getTitle().getString());
                    for (var field : mc.screen.getClass().getDeclaredFields()) {
                        if (!net.minecraft.network.chat.Component.class.isAssignableFrom(field.getType())) continue;
                        field.setAccessible(true);
                        var text = (net.minecraft.network.chat.Component)field.get(mc.screen);
                        if (text != null) System.out.println("BOOK_SESSION screen text=" + text.getString());
                    }
                }
                if (!connecting && elapsed > 50 && mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.ConnectScreen)) {
                    String local = "127.0.0.1:25933";
                    System.out.println("BOOK_SESSION client connecting from " + mc.screen.getClass().getName());
                    net.minecraft.client.gui.screens.ConnectScreen.startConnecting(mc.screen, mc,
                            net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(local),
                            new net.minecraft.client.multiplayer.ServerData("Book verification", local, false), false);
                    connecting = true;
                }
                return;
            }
            if (stage == 0) {
                var wheel = new SpellSelectionManager(mc.player);
                if (wheel.getSpellCount() != 2 || !Files.exists(BookSession.signals.resolve("table"))) return;
                var ice = wheel.getAllSpells().stream().filter(o -> o.spellData.getSpell() == SpellRegistry.ICICLE_SPELL.get()).findFirst().orElseThrow();
                idx = ice.globalIndex;
                wheel.makeSelection(idx);
                PacketDistributor.sendToServer(new QuickCastPacket(idx));
                System.out.println("BOOK_SESSION client native wheel.makeSelection and QuickCastPacket sent, index=" + idx + " source=" + ice.slot);
                stage = 1;
            } else if (stage == 1 && Files.exists(BookSession.signals.resolve("cast"))) {
                var pos = BlockPos.of(Long.parseLong(Files.readString(BookSession.signals.resolve("table"))));
                var action = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
                System.out.println("BOOK_SESSION client used real inscription block, interaction=" + action);
                stage = 2;
            } else if (stage == 2 && Files.exists(BookSession.signals.resolve("second")) && mc.player.containerMenu instanceof InscriptionTableMenu menu) {
                var read = ISpellContainer.get(menu.getSpellBookSlot().getItem()).getSpellAtIndex(0);
                if (read.getSpell() != SpellRegistry.ICICLE_SPELL.get()) return;
                mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, menu.getSpellBookSlot().index, 1, ClickType.PICKUP, mc.player);
                System.out.println("BOOK_SESSION client saw icicle book, sent ordinary right-click on native book slot");
                stage = 3;
            } else if (stage == 3 && Files.exists(BookSession.signals.resolve("first")) && mc.player.containerMenu instanceof InscriptionTableMenu menu
                    && mc.screen instanceof AbstractContainerScreen<?> screen) {
                var slot = menu.getSpellBookSlot();
                if (ISpellContainer.get(slot.getItem()).getSpellAtIndex(0).getSpell() != SpellRegistry.FIREBOLT_SPELL.get()) return;
                var w = mc.getWindow();
                double x = (screen.getGuiLeft() + slot.x + 8.5) * w.getScreenWidth() / w.getGuiScaledWidth();
                double y = (screen.getGuiTop() + slot.y + 8.5) * w.getScreenHeight() / w.getGuiScaledHeight();
                ObfuscationReflectionHelper.findMethod(MouseHandler.class,"m_91561_",long.class,double.class,double.class).invoke(mc.mouseHandler,w.getWindow(),x,y);
                mc.getToasts().clear();
                mc.gui.getChat().clearMessages(false);
                System.out.println("BOOK_SESSION client and server agree after click, native screen=" + screen.getClass().getName());
                stage = 4;
            }
        } catch (Throwable fail) { fail(mc, fail); }
    }

    @SubscribeEvent
    public static void tip(RenderTooltipEvent.GatherComponents event) {
        if (stage != 4) return;
        for (var e : event.getTooltipElements()) {
            if (e.left().map(t -> t.getString().contains("右键此格") || t.getString().contains("Right-click this slot")).orElse(false)) tooltip = true;
        }
    }

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || stage != 4 || !tooltip || ++frames < 6) return;
        var mc = Minecraft.getInstance();
        try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(Path.of("inscription-books.png"));
            System.out.println("BOOK_SESSION PASS real client signed quickcast, both menu endpoints, localized hover; screenshot=" + image.getWidth() + "x" + image.getHeight());
            Files.writeString(BookSession.signals.resolve("done"), "PASS");
            stage = 5;
            mc.stop();
        } catch (Throwable fail) { fail(mc, fail); }
    }

    private static void fail(Minecraft mc, Throwable error) {
        error.printStackTrace();
        try { Files.writeString(BookSession.signals.resolve("failed"), error.toString()); } catch (Exception ignored) {}
        stage = 5;
        mc.stop();
    }
}
