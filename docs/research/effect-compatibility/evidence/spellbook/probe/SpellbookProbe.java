package dev.icc.research.probe;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.icc.research.books.FusionBookAccess;
import dev.infinitecurios.fusion.FusionData;
import io.netty.buffer.Unpooled;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.capabilities.magic.MagicManager;
import io.redspace.ironsspellbooks.entity.spells.firebolt.FireboltProjectile;
import io.redspace.ironsspellbooks.entity.spells.icicle.IcicleProjectile;
import io.redspace.ironsspellbooks.gui.overlays.SpellSelection;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import top.theillusivec4.curios.api.CuriosApi;

@Mod("icc_spellbook_probe")
public final class SpellbookProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private boolean ran;
    private FakePlayer caster;
    private int firebolts;
    private int icicles;

    public SpellbookProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::onTick);
        MinecraftForge.EVENT_BUS.addListener(this::onEntity);
    }

    private void onEntity(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Projectile projectile) || caster == null || projectile.getOwner() != caster) return;
        if (projectile instanceof FireboltProjectile) firebolts++;
        if (projectile instanceof IcicleProjectile) icicles++;
    }

    private void onTick(TickEvent.ServerTickEvent event) {
        if (ran || event.phase != TickEvent.Phase.END) return;
        ran = true;
        try {
            boolean adapter = ModList.get().isLoaded("icc_spellbook_experiment");
            LOG.info("BOOK_RESEARCH adapter={} forge={} curios={} irons={} release={}", adapter,
                    version("forge"), version("curios"), version("irons_spellbooks"), version("infinitecurios"));
            var level = event.getServer().overworld();
            for (String slot : List.of("bareBook", "spellbook", "ring")) {
                caster = player(level);
                String physical = "bareBook".equals(slot) ? "spellbook" : slot;
                ItemStack book = book(SpellRegistry.FIREBOLT_SPELL.get(), 1);
                ItemStack equipped = "bareBook".equals(slot) ? book : FusionData.combine(book, item("mana_ring"), caster);
                wear(caster, physical, equipped);
                var selector = new SpellSelectionManager(caster);
                LOG.info("BOOK_RESEARCH case={} choices={}", slot, describe(selector));
                if (adapter || "bareBook".equals(slot)) {
                    require(selector.getSpellCount() == 1, "Expected exactly one choice");
                    castSpell(caster, selector, SpellRegistry.FIREBOLT_SPELL.get(), slot);
                } else {
                    require(selector.getSpellCount() == 0, "Control unexpectedly found the fused spell");
                }
                wear(caster, physical, ItemStack.EMPTY);
                require(new SpellSelectionManager(caster).getSpellCount() == 0, "Unequipped book is still selectable");
                caster.discard();
            }
            if (adapter) twoBooks(level);
            LOG.info("BOOK_RESEARCH PASS");
        } catch (Throwable e) {
            LOG.error("BOOK_RESEARCH FAIL", e);
        } finally {
            event.getServer().halt(false);
        }
    }

    private void castSpell(FakePlayer p, SpellSelectionManager selector, AbstractSpell requested, String scenario) {
        var option = selector.getAllSpells().stream().filter(o -> o.spellData.getSpell() == requested)
                .findFirst().orElseThrow();
        require(option.getCastSource() == CastSource.SPELLBOOK, "Wrong cast source");
        // Round-trip ISS's selection payload, then use the same state setter and casting entry
        // point as the server's SelectSpellPacket and CastPacket handlers.
        var selected = new SpellSelection();
        selected.makeSelection(option.slot, option.slotIndex);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        var received = new SpellSelection();
        try { selected.writeToBuffer(buf); received.readFromBuffer(buf); } finally { buf.release(); }
        MagicData magic = MagicData.getPlayerMagicData(p);
        magic.getSyncedData().setSpellSelection(received);
        var chosen = new SpellSelectionManager(p).getSelection();
        require(chosen != null && chosen.slot.equals(option.slot)
                && chosen.spellData.getSpell() == requested, "ISS lost the selected source");
        magic.setMana(100);
        int oldFire = firebolts;
        int oldIce = icicles;
        boolean started = Utils.serverSideInitiateCast(p);
        // CastPacket starts a cast. ISS's normal level tick completes it for players in that level.
        var manager = new MagicManager();
        for (int tick = 0; tick < 30 && magic.isCasting(); tick++) manager.tick(p.level());
        int fire = firebolts - oldFire;
        int ice = icicles - oldIce;
        LOG.info("BOOK_RESEARCH castCase={} selected={} spell={} accepted={} manaBefore=100 manaAfter={} firebolts={} icicles={}",
                scenario, chosen.slot, requested.getSpellId(), started, magic.getMana(), fire, ice);
        boolean correctEntity = requested == SpellRegistry.FIREBOLT_SPELL.get() ? fire == 1 && ice == 0 : ice == 1 && fire == 0;
        require(started && magic.getMana() < 100 && correctEntity, "Selected spell did not produce the expected entity");
    }

    private void twoBooks(ServerLevel level) {
        caster = player(level);
        ItemStack one = book(SpellRegistry.FIREBOLT_SPELL.get(), 1);
        ItemStack two = book(SpellRegistry.ICICLE_SPELL.get(), 1);
        ItemStack result = FusionData.combine(FusionData.combine(one, two, caster), item("mana_ring"), caster);
        wear(caster, "ring", result);
        var manager = new SpellSelectionManager(caster);
        var options = manager.getAllSpells();
        require(options.size() == 2 && !options.get(0).slot.equals(options.get(1).slot), "Two books collided");
        var wanted = options.stream().filter(o -> o.spellData.getSpell() == SpellRegistry.ICICLE_SPELL.get()).findFirst().orElseThrow();
        var selectedBook = FusionBookAccess.resolve(caster, wanted.slot).orElseThrow();
        var updated = ISpellContainer.get(selectedBook).mutableCopy();
        require(updated.removeSpell(SpellRegistry.ICICLE_SPELL.get())
                        && updated.addSpell(SpellRegistry.ICICLE_SPELL.get(), 2, false), "Cannot change the spell level");
        ISpellContainer.set(selectedBook, updated.toImmutable());
        var loaded = ItemStack.of(result.save(new CompoundTag()));
        wear(caster, "ring", ItemStack.EMPTY);
        require(FusionBookAccess.resolve(caster, wanted.slot).isEmpty(), "Unequipped key still resolved");
        wear(caster, "ring", loaded);
        var observed = describe(new SpellSelectionManager(caster));
        require(observed.stream().anyMatch(s -> s.startsWith("irons_spellbooks:icicle@2:"))
                && observed.stream().anyMatch(s -> s.startsWith("irons_spellbooks:firebolt@1:")),
                "Writeback modified the wrong book or was lost after reload");
        LOG.info("BOOK_RESEARCH twoBooksSavedAndReloaded={} removedLookup=empty", observed);
        var global = Utils.getPlayerSpellbookStack(caster);
        LOG.info("BOOK_RESEARCH nativeUnqualifiedBookGetterWithTwoBooksInRing={}", global == null ? "null" : global);
        castSpell(caster, new SpellSelectionManager(caster), SpellRegistry.FIREBOLT_SPELL.get(), "two-books-ring/first");
        castSpell(caster, new SpellSelectionManager(caster), SpellRegistry.ICICLE_SPELL.get(), "two-books-ring/second");
        wear(caster, "ring", ItemStack.EMPTY);
        var duplicate = FusionData.combine(book(SpellRegistry.FIREBOLT_SPELL.get(), 1),
                book(SpellRegistry.FIREBOLT_SPELL.get(), 2), caster);
        wear(caster, "spellbook", duplicate);
        var deduplicated = describe(new SpellSelectionManager(caster));
        LOG.info("BOOK_RESEARCH sameSpellDifferentLevels choices={}", deduplicated);
        require(deduplicated.size() == 1 && deduplicated.get(0).startsWith("irons_spellbooks:firebolt@2:"),
                "ISS did not retain the stronger duplicate spell");
        wear(caster, "spellbook", ItemStack.EMPTY);
        ItemStack replacement = book(SpellRegistry.FIREBOLT_SPELL.get(), 1);
        replacement.getOrCreateTag().putString("ResearchBookMarker", "replacement");
        wear(caster, "ring", FusionData.combine(item("mana_ring"), replacement, caster));
        var mistaken = FusionBookAccess.resolve(caster, wanted.slot).orElseThrow();
        require(mistaken.getTag() != null && mistaken.getTag().getString("ResearchBookMarker").equals("replacement"),
                "Did not reproduce the positional-key reuse");
        require(ISpellContainer.get(mistaken).getSpellAtIndex(0).getSpell() == SpellRegistry.FIREBOLT_SPELL.get(),
                "The stale key should now point to a firebolt book");
        LOG.info("BOOK_RESEARCH staleKey={} formerSpell=icicle@2 replacementSpell=firebolt@1 marker=replacement redirected=true",
                wanted.slot);
        wear(caster, "ring", ItemStack.EMPTY);
        caster.discard();
    }

    private static List<String> describe(SpellSelectionManager manager) {
        return manager.getAllSpells().stream().map(o -> o.spellData.getSpell().getSpellId() + "@"
                + o.spellData.getLevel() + ":" + o.slot).toList();
    }

    private static FakePlayer player(ServerLevel level) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BookStudy"));
        p.setGameMode(GameType.SURVIVAL);
        var spawn = level.getSharedSpawnPos();
        p.setPos(spawn.getX() + 0.5, spawn.getY() + 5, spawn.getZ() + 0.5);
        level.addNewPlayer(p);
        return p;
    }

    private static void wear(FakePlayer p, String slot, ItemStack stack) {
        var handler = CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getStacksHandler(slot).orElseThrow().getStacks();
        require(stack.isEmpty() || handler.isItemValid(0, stack), "Cannot equip in " + slot);
        handler.setStackInSlot(0, stack);
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(p));
    }

    private static ItemStack item(String path) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation("irons_spellbooks", path)).getDefaultInstance();
    }

    private static ItemStack book(AbstractSpell spell, int level) {
        var book = item("copper_spell_book");
        var contents = ISpellContainer.getOrCreate(book).mutableCopy();
        require(contents.addSpell(spell, level, false), "Cannot inscribe spell");
        ISpellContainer.set(book, contents.toImmutable());
        return book;
    }

    private static String version(String id) {
        return ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString();
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
