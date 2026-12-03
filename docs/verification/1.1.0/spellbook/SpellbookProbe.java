package dev.icc.verification.books;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.compat.iron.FusedSpellbooks;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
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
import io.redspace.ironsspellbooks.gui.inscription_table.InscriptionTableMenu;
import io.redspace.ironsspellbooks.network.casting.QuickCastPacket;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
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
            require(!adapter && version("infinitecurios").equals("1.1.0"), "Requires official 1.1.0 without experiment");
            LOG.info("BOOK_RELEASE adapter={} forge={} curios={} irons={} release={}", adapter,
                    version("forge"), version("curios"), version("irons_spellbooks"), version("infinitecurios"));
            var level = event.getServer().overworld();
            for (String slot : List.of("bareBook", "spellbook", "ring")) {
                caster = player(level);
                String physical = "bareBook".equals(slot) ? "spellbook" : slot;
                ItemStack book = book(SpellRegistry.FIREBOLT_SPELL.get(), 1);
                ItemStack equipped = "bareBook".equals(slot) ? book : FusionData.combine(book, item("mana_ring"), caster);
                wear(caster, physical, equipped);
                var selector = new SpellSelectionManager(caster);
                LOG.info("BOOK_RELEASE case={} choices={}", slot, describe(selector));
                require(selector.getSpellCount() == 1, "Expected exactly one choice");
                castSpell(caster, selector, SpellRegistry.FIREBOLT_SPELL.get(), slot);
                wear(caster, physical, ItemStack.EMPTY);
                require(new SpellSelectionManager(caster).getSpellCount() == 0, "Unequipped book is still selectable");
                caster.discard();
            }
            twoBooks(level);
            legacyAndQuick(level);
            nearQuota(level);
            LOG.info("BOOK_RELEASE PASS");
        } catch (Throwable e) {
            LOG.error("BOOK_RELEASE FAIL", e);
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
        LOG.info("BOOK_RELEASE castCase={} selected={} spell={} accepted={} manaBefore=100 manaAfter={} firebolts={} icicles={}",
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
        var selectedBook = FusedSpellbooks.resolve(caster, wanted.slot).orElseThrow();
        editSecond(caster, result, wanted, selectedBook);
        require(FusedSpellbooks.resolve(caster, wanted.slot).isEmpty(), "Edited source revision is still current");
        var loaded = ItemStack.of(result.save(new CompoundTag()));
        wear(caster, "ring", ItemStack.EMPTY);
        require(FusedSpellbooks.resolve(caster, wanted.slot).isEmpty(), "Unequipped key still resolved");
        wear(caster, "ring", loaded);
        var observed = describe(new SpellSelectionManager(caster));
        require(observed.stream().anyMatch(s -> s.startsWith("irons_spellbooks:icicle@2:"))
                && observed.stream().anyMatch(s -> s.startsWith("irons_spellbooks:firebolt@1:")),
                "Writeback modified the wrong book or was lost after reload");
        LOG.info("BOOK_RELEASE twoBooksSavedAndReloaded={} removedLookup=empty", observed);
        var global = Utils.getPlayerSpellbookStack(caster);
        LOG.info("BOOK_RELEASE nativeUnqualifiedBookGetterWithTwoBooksInRing={}", global == null ? "null" : global);
        castSpell(caster, new SpellSelectionManager(caster), SpellRegistry.FIREBOLT_SPELL.get(), "two-books-ring/first");
        castSpell(caster, new SpellSelectionManager(caster), SpellRegistry.ICICLE_SPELL.get(), "two-books-ring/second");
        wear(caster, "ring", ItemStack.EMPTY);
        var duplicate = FusionData.combine(book(SpellRegistry.FIREBOLT_SPELL.get(), 1),
                book(SpellRegistry.FIREBOLT_SPELL.get(), 2), caster);
        var emptyBook = item("copper_spell_book");
        ISpellContainer.remove(emptyBook);
        duplicate = FusionData.combine(duplicate, emptyBook, caster);
        wear(caster, "spellbook", duplicate);
        var deduplicated = describe(new SpellSelectionManager(caster));
        LOG.info("BOOK_RELEASE sameSpellDifferentLevels choices={}", deduplicated);
        require(deduplicated.size() == 1 && deduplicated.get(0).startsWith("irons_spellbooks:firebolt@2:"),
                "ISS did not retain the stronger duplicate spell");
        var stronger = new SpellSelectionManager(caster).getSpellSlot(0);
        MagicData.getPlayerMagicData(caster).getSyncedData().setSpellSelection(new SpellSelection(stronger.slot, stronger.slotIndex));
        var nativeMenu = new InscriptionTableMenu(9, caster.getInventory(), ContainerLevelAccess.create(level, caster.blockPosition()));
        AbstractContainerMenu cycle = nativeMenu;
        var slot = nativeMenu.getSpellBookSlot();
        require(ISpellContainer.get(slot.getItem()).getSpellAtIndex(0).getLevel() == 2, "Table did not begin on stronger selection");
        cycle.clicked(slot.index, 1, ClickType.PICKUP, caster);
        require(slot.getItem() == FusionData.components(duplicate).get(2) && ISpellContainer.get(slot.getItem()).getActiveSpells().isEmpty(),
                "Could not switch to empty spellbook");
        var scroll = item("scroll");
        ISpellContainer.createScrollContainer(SpellRegistry.ICICLE_SPELL.get(), 1, scroll);
        nativeMenu.getScrollSlot().set(scroll);
        cycle.clickMenuButton(caster, 0);
        cycle.clickMenuButton(caster, -1);
        require(ISpellContainer.get(slot.getItem()).getSpellAtIndex(0).getSpell() == SpellRegistry.ICICLE_SPELL.get(), "Could not inscribe blank book");
        cycle.clicked(slot.index, 1, ClickType.PICKUP, caster);
        require(ISpellContainer.get(slot.getItem()).getSpellAtIndex(0).getLevel() == 1 && slot.getItem() == FusionData.components(duplicate).get(0),
                "Could not choose weaker duplicate book");
        cycle.removed(caster);
        require(equipped(caster, "spellbook") == duplicate && caster.getInventory().isEmpty(), "Cycling damaged physical contents");
        LOG.info("BOOK_RELEASE nativeBookCycle=stronger,empty,weaker blankBookInscribe=icicle@1 noDuplicate=true");
        wear(caster, "spellbook", ItemStack.EMPTY);
        wear(caster, "ring", ItemStack.EMPTY);
        caster.discard();
    }

    private static void editSecond(FakePlayer player, ItemStack fusion, SpellSelectionManager.SelectionOption option,
                                   ItemStack selectedBook) {
        MagicData.getPlayerMagicData(player).getSyncedData().setSpellSelection(new SpellSelection(option.slot, option.slotIndex));
        var nativeMenu = new InscriptionTableMenu(7, player.getInventory(), ContainerLevelAccess.create(player.level(), player.blockPosition()));
        AbstractContainerMenu menu = nativeMenu;
        int bookSlot = nativeMenu.getSpellBookSlot().index;
        require(nativeMenu.getSpellBookSlot().getItem() == selectedBook, "Native table did not bind second book");
        for (var type : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW, ClickType.CLONE)) {
            menu.clicked(bookSlot, 0, type, player);
            require(menu.getCarried().isEmpty() && nativeMenu.getSpellBookSlot().getItem() == selectedBook, "Extracted virtual book");
        }
        require(menu.quickMoveStack(player, bookSlot).isEmpty(), "Shift transfer extracted virtual book");
        menu.clickMenuButton(player, 0);
        menu.clicked(nativeMenu.getResultSlot().index, 0, ClickType.PICKUP, player);
        var extracted = menu.getCarried();
        require(!extracted.isEmpty() && ISpellContainer.get(extracted).getSpellAtIndex(0).getSpell() == SpellRegistry.ICICLE_SPELL.get()
                && ISpellContainer.get(selectedBook).getActiveSpells().isEmpty(), "Removing spell from second book failed");
        menu.setCarried(ItemStack.EMPTY);
        var scroll = item("scroll");
        ISpellContainer.createScrollContainer(SpellRegistry.ICICLE_SPELL.get(), 2, scroll);
        nativeMenu.getScrollSlot().set(scroll);
        menu.clickMenuButton(player, 0);
        menu.clickMenuButton(player, -1);
        require(nativeMenu.getScrollSlot().getItem().isEmpty()
                && ISpellContainer.get(selectedBook).getSpellAtIndex(0).getLevel() == 2, "Native inscription did not consume scroll and change second book");
        menu.removed(player);
        require(equipped(player, "ring") == fusion && equipped(player, "spellbook").isEmpty()
                && player.getInventory().isEmpty(), "Closing inscription table lost or duplicated an item");
        LOG.info("BOOK_RELEASE nativeInscription select=second slot=ring blockPickupShiftSwapThrowClone=true extract=icicle@1 inscribe=icicle@2 consumed=1 duplicateBooks=0");
    }

    private static ItemStack equipped(FakePlayer player, String slot) {
        return CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getStacksHandler(slot).orElseThrow()
                .getStacks().getStackInSlot(0);
    }

    private void legacyAndQuick(ServerLevel level) throws ReflectiveOperationException {
        caster = player(level);
        var fusion = FusionData.combine(item("mana_ring"), book(SpellRegistry.FIREBOLT_SPELL.get(), 1), caster);
        // The old schema had no top-level fusion identity or explicit component ordinals.
        var fixture = fusion.save(new CompoundTag());
        if (fixture.contains("tag")) fixture.getCompound("tag").remove("InfiniteCuriosIdentity");
        fusion = ItemStack.of(fixture);
        require(FusionData.identity(fusion, false).isEmpty(), "Legacy fixture already has an ID");
        wear(caster, "spellbook", fusion);
        var id = FusionData.identity(fusion, false).orElseThrow();
        var original = new SpellSelectionManager(caster).getSpellSlot(0);
        var quick = FusedSpellbooks.quickCastKey(caster, 0);
        require(!quick.isEmpty(), "Missing quick cast source");
        FusionData.components(fusion).get(0).shrink(1);
        var saved = ItemStack.of(fusion.save(new CompoundTag()));
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        ItemStack shared;
        try { wire.writeItem(saved); shared = wire.readItem(); } finally { wire.release(); }
        require(FusionData.identity(shared, false).orElseThrow().equals(id), "Share lost fusion UUID");
        var itemId = new ResourceLocation("irons_spellbooks", "copper_spell_book");
        require(FusionData.resolveComponent(shared, id, 1, itemId).isPresent()
                && FusionData.resolveComponent(shared, id, 0, itemId).isEmpty(), "Share renumbered surviving book");
        wear(caster, "spellbook", saved);
        require(original.slot.equals(new SpellSelectionManager(caster).getSpellSlot(0).slot), "Reload changed surviving book key");
        var nativeMenu = new InscriptionTableMenu(8, caster.getInventory(), ContainerLevelAccess.create(level, caster.blockPosition()));
        AbstractContainerMenu menu = nativeMenu;
        menu.clickMenuButton(caster, 0);
        require(!nativeMenu.getResultSlot().getItem().isEmpty(), "No native extract before replacement");
        var replacement = FusionData.combine(item("mana_ring"), book(SpellRegistry.FIREBOLT_SPELL.get(), 1), caster);
        wear(caster, "spellbook", replacement);
        menu.clicked(nativeMenu.getResultSlot().index, 0, ClickType.PICKUP, caster);
        require(menu.getCarried().isEmpty() && nativeMenu.getSpellBookSlot().getItem().isEmpty(), "Old editor extracted a scroll after replacement");
        menu.removed(caster);
        require(equipped(caster, "spellbook") == replacement && caster.getInventory().isEmpty(), "Old editor overwrote or duplicated equipment");
        var magic = MagicData.getPlayerMagicData(caster);
        magic.setMana(100);
        magic.getSyncedData().setSpellSelection(new SpellSelection(original.slot, original.slotIndex));
        int fired = firebolts;
        require(FusedSpellbooks.resolve(caster, original.slot).isEmpty() && !Utils.serverSideInitiateCast(caster), "Stale cast accepted");
        quickPacket(caster, quick);
        quickPacket(caster, "");
        require(!magic.isCasting() && magic.getMana() == 100 && firebolts == fired, "Stale or unsigned shortcut cast a replacement");
        quickPacket(caster, FusedSpellbooks.quickCastKey(caster, 0));
        var ticks = new MagicManager();
        for (int i = 0; i < 30 && magic.isCasting(); i++) ticks.tick(level);
        require(magic.getMana() < 100 && firebolts == fired + 1, "Current native quick cast failed");
        LOG.info("BOOK_RELEASE legacyIdMigrated={} sparseOrdinal=1 networkShare=true staleSameSlotSameBookCast=false staleQuick=false unsignedQuick=false liveQuickMana={} firebolts=1 replacedOpenTable=noOverwriteOrDupe", id, magic.getMana());
        wear(caster, "spellbook", ItemStack.EMPTY);
        require(FusedSpellbooks.quickCastKey(caster, 0).isEmpty(), "Shortcut survived unequip");
        caster.discard();
    }

    private static void quickPacket(FakePlayer player, String expected) throws ReflectiveOperationException {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        QuickCastPacket roundTrip;
        try {
            buffer.writeInt(0);
            if (!expected.isEmpty()) buffer.writeUtf(expected);
            var packet = new QuickCastPacket(buffer);
            require(!buffer.isReadable(), "Native packet decoder ignored source");
            buffer.clear();
            packet.toBytes(buffer);
            roundTrip = new QuickCastPacket(buffer);
        } finally { buffer.release(); }
        var connection = new Connection(PacketFlow.SERVERBOUND);
        connection.setListener(player.connection);
        var make = NetworkEvent.Context.class.getDeclaredConstructor(Connection.class, NetworkDirection.class, int.class);
        make.setAccessible(true);
        var context = make.newInstance(connection, NetworkDirection.PLAY_TO_SERVER, 0);
        require(context.getSender() == player && roundTrip.handle(() -> context), "Invalid serverbound packet context");
    }

    private void nearQuota(ServerLevel level) {
        caster = player(level);
        var fusion = FusionData.combine(book(SpellRegistry.FIREBOLT_SPELL.get(), 1), item("mana_ring"), caster);
        var leaf = FusionData.components(fusion).get(0);
        int low = 2 * 1024 * 1024 - 32768;
        int high = 2 * 1024 * 1024;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            leaf.getOrCreateTag().putByteArray("Padding", new byte[mid]);
            if (fitsOldWire(fusion)) low = mid;
            else high = mid - 1;
        }
        leaf.getOrCreateTag().putByteArray("Padding", new byte[low]);
        require(fitsOldWire(fusion) && !FusionData.canSyncWithIdentity(fusion) && FusionData.identity(fusion, true).isEmpty(),
                "Near-limit 1.0 save was made unsendable");
        AbstractContainerMenu station = new StationMenu(10, caster.getInventory());
        station.getSlot(0).set(leaf);
        station.getSlot(1).set(item("mana_ring"));
        require(station.getSlot(2).getItem().isEmpty(), "Station offered a result that would exceed quota after UUID assignment");
        leaf.getOrCreateTag().putByteArray("Padding", new byte[low - 1024]);
        station.getSlot(0).set(leaf);
        var allowed = station.getSlot(2).getItem();
        require(!allowed.isEmpty() && FusionData.identity(allowed, false).isEmpty() && FusionData.identity(allowed, true).isPresent()
                && fitsOldWire(allowed), "Station rejected a legal result or altered its preview identity");
        LOG.info("BOOK_RELEASE quotaBoundary={} legacyReadable=true legacyAssignmentDeferred=true overLimitPreview=blocked belowLimitAssignedAndReadable=true", low);
        caster.discard();
    }

    private static boolean fitsOldWire(ItemStack stack) {
        var packet = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.writeItem(stack);
            packet.readItem();
            return true;
        } catch (RuntimeException exceedsLimit) {
            return false;
        } finally { packet.release(); }
    }

    private static List<String> describe(SpellSelectionManager manager) {
        return manager.getAllSpells().stream().map(o -> o.spellData.getSpell().getSpellId() + "@"
                + o.spellData.getLevel() + ":" + o.slot).toList();
    }

    private static FakePlayer player(ServerLevel level) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BookRelease"));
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

