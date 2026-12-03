package dev.icc.verification.booksession;

import dev.infinitecurios.fusion.FusionData;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.entity.spells.icicle.IcicleProjectile;
import io.redspace.ironsspellbooks.gui.inscription_table.InscriptionTableMenu;
import io.redspace.ironsspellbooks.registries.BlockRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;

@Mod("icc_book_session")
public final class BookSession {
    static final Path signals = Path.of("..", "signals");
    private int ticks, ownerProjectiles;
    private boolean equipped, sawSecond, sawFirst;
    private ServerPlayer wearer;

    public BookSession() {
        MinecraftForge.EVENT_BUS.addListener(this::tick);
        MinecraftForge.EVENT_BUS.addListener(this::joined);
    }

    private void joined(EntityJoinLevelEvent event) {
        if (wearer != null && event.getEntity() instanceof IcicleProjectile && event.getEntity() instanceof Projectile p && p.getOwner() == wearer)
            ownerProjectiles++;
    }

    private void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (Files.exists(signals.resolve("done")) || Files.exists(signals.resolve("failed"))) { server.halt(false); return; }
            if (server.getPlayerList().getPlayers().isEmpty()) return;
            if (++ticks < 25) return;
            if (!equipped) {
                wearer = server.getPlayerList().getPlayers().get(0);
                var p = wearer;
                var spot = p.blockPosition().above(3);
                var world = p.serverLevel();
                for (int dx = -2; dx <= 2; dx++) for (int dz = -1; dz <= 4; dz++)
                    world.setBlockAndUpdate(spot.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                world.setBlockAndUpdate(spot, BlockRegistry.INSCRIPTION_TABLE_BLOCK.get().defaultBlockState());
                p.teleportTo(world, spot.getX()+0.5, spot.getY(), spot.getZ()+2.5, 180, 20);
                var fused = FusionData.combine(FusionData.combine(book(SpellRegistry.FIREBOLT_SPELL.get()), book(SpellRegistry.ICICLE_SPELL.get()), p), item("mana_ring"), p);
                var handler = CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getStacksHandler("ring").orElseThrow().getStacks();
                handler.setStackInSlot(0, fused);
                MagicData.getPlayerMagicData(p).setMana(100);
                Files.writeString(signals.resolve("table"), Long.toString(spot.asLong()));
                equipped = true;
                System.out.println("BOOK_SESSION server equipped two books in ring, marker=" + spot);
            }
            if (ownerProjectiles == 1 && !Files.exists(signals.resolve("cast"))) {
                var magic = MagicData.getPlayerMagicData(wearer);
                String msg = magic.getSyncedData().getSpellSelection().equipmentSlot + " mana=" + magic.getMana() + " ownedIcicle=1";
                if (!msg.startsWith("spellbook/infinitecurios/ring/0/")) throw new AssertionError("Wrong selected source " + msg);
                Files.writeString(signals.resolve("cast"), msg);
                System.out.println("BOOK_SESSION server received selected source and physical quick-cast projectile " + msg);
            }
            if (wearer.containerMenu instanceof InscriptionTableMenu menu) {
                var data = ISpellContainer.get(menu.getSpellBookSlot().getItem()).getSpellAtIndex(0);
                if (data.getSpell() == SpellRegistry.ICICLE_SPELL.get() && !sawSecond) {
                    sawSecond = true;
                    Files.writeString(signals.resolve("second"), "icicle");
                    System.out.println("BOOK_SESSION server menu initial=icicle");
                }
                if (sawSecond && data.getSpell() == SpellRegistry.FIREBOLT_SPELL.get() && !sawFirst) {
                    sawFirst = true;
                    Files.writeString(signals.resolve("first"), "firebolt");
                    System.out.println("BOOK_SESSION server received right-click, resulting book=firebolt");
                }
            }
        } catch (Throwable e) {
            e.printStackTrace();
            try { Files.writeString(signals.resolve("failed"), e.toString()); } catch (Exception ignored) {}
            server.halt(false);
        }
    }

    private static ItemStack item(String path) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation("irons_spellbooks", path)).getDefaultInstance();
    }

    private static ItemStack book(AbstractSpell spell) {
        var book = item("copper_spell_book");
        var data = ISpellContainer.getOrCreate(book).mutableCopy();
        if (!data.addSpell(spell, 1, false)) throw new AssertionError("Failed to initialize source book");
        ISpellContainer.set(book, data.toImmutable());
        return book;
    }
}
