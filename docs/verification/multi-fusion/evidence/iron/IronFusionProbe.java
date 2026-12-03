package dev.infinitecurios.probe;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import top.theillusivec4.curios.api.CuriosApi;

@Mod("iron_fusion_probe")
public final class IronFusionProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<String> ITEMS = List.of("irons_spellbooks:mana_ring",
            "irons_spellbooks:heavy_chain_necklace", "esoteric_spell:rising_inolia_ring");
    private static final List<String> SLOTS = List.of("ring", "necklace", "head");
    private boolean ran;

    public IronFusionProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::test);
    }

    private void test(TickEvent.ServerTickEvent event) {
        if (ran || event.phase != TickEvent.Phase.END) return;
        ran = true;
        try {
            verify(event.getServer().overworld());
            LOG.info("IRON_FUSION PASS");
        } catch (Throwable failure) {
            LOG.error("IRON_FUSION FAIL", failure);
        } finally {
            event.getServer().halt(false);
        }
    }

    private record Stats(Map<String, Double> attributes, boolean mayFly) {
        static Stats read(FakePlayer player) {
            Map<String, Double> values = new TreeMap<>();
            for (Attribute attr : ForgeRegistries.ATTRIBUTES.getValues()) {
                if (player.getAttributes().hasAttribute(attr)) {
                    values.put(ForgeRegistries.ATTRIBUTES.getKey(attr).toString(), player.getAttributeValue(attr));
                }
            }
            return new Stats(values, player.getAbilities().mayfly);
        }

        String changes(Stats empty) {
            Map<String, String> changed = new TreeMap<>();
            attributes.forEach((k, v) -> {
                Double baseline = empty.attributes.get(k);
                if (!v.equals(baseline)) changed.put(k, baseline + "->" + v);
            });
            return "attributes=" + changed + ", mayFly=" + mayFly;
        }
    }

    private static void verify(ServerLevel level) {
        for (String id : List.of("forge", "curios", "infinitecurios", "irons_spellbooks", "esoteric_spell", "dream_relics")) {
            LOG.info("IRON_FUSION mod={} version={}", id,
                    ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion());
        }
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "IronFusionTest"));
        p.setGameMode(GameType.SURVIVAL);
        BlockPos table = level.getSharedSpawnPos().above(2);
        level.setBlockAndUpdate(table, InfiniteCurios.STATION.get().defaultBlockState());
        p.setPos(table.getX() + 0.5, table.getY() + 1, table.getZ() + 0.5);
        tick(p);
        Stats base = Stats.read(p);
        require(!base.mayFly(), "Survival player should start without a flight grant");
        for (int i = 0; i < ITEMS.size(); i++) {
            equip(p, SLOTS.get(i), stack(i));
            Stats single = Stats.read(p);
            require(!single.equals(base), "No measurable standalone effect for " + ITEMS.get(i));
            if (i == 2) require(single.mayFly(), "The original head accessory must grant flight");
            LOG.info("IRON_FUSION single={} slot={} {}", ITEMS.get(i), SLOTS.get(i), single.changes(base));
            equip(p, SLOTS.get(i), ItemStack.EMPTY);
            checkState(p, base, "standalone removal", base);
        }

        equip(p, "ring", stack(0));
        equip(p, "necklace", stack(1));
        Stats pairBaseline = Stats.read(p);
        equip(p, "head", stack(2));
        Stats tripleBaseline = Stats.read(p);
        for (String slot : SLOTS) equip(p, slot, ItemStack.EMPTY);
        checkState(p, base, "three-original removal", base);

        ItemStack pair = craft(p, table, stack(0), stack(1));
        require(order(pair).equals(ITEMS.subList(0, 2)), "First craft lost source identity/order");
        for (String slot : SLOTS.subList(0, 2)) {
            equip(p, slot, pair);
            checkState(p, pairBaseline, "pair " + slot, base);
            equip(p, slot, ItemStack.EMPTY);
            checkState(p, base, "pair removed " + slot, base);
        }

        ItemStack triple = craft(p, table, pair, stack(2));
        require(order(triple).equals(ITEMS), "Second craft lost source identity/order");
        ItemStack loaded = ItemStack.of(triple.save(new CompoundTag()));
        require(order(loaded).equals(ITEMS), "Saved/reloaded result changed source identity/order");
        for (String slot : SLOTS) {
            equip(p, slot, loaded);
            checkState(p, tripleBaseline, "triple (item NBT reloaded) " + slot, base);
            tick(p);
            checkState(p, tripleBaseline, "triple second tick " + slot, base);
            equip(p, slot, ItemStack.EMPTY);
            checkState(p, base, "triple removed " + slot, base);
        }
        LOG.info("IRON_FUSION attributeFlightSuite=PASS");
        verifyAstralNecklace(p, level, table);
        verifySpellbook(p, table);
        p.discard();
    }

    private static void verifyAstralNecklace(FakePlayer p, ServerLevel level, BlockPos table) {
        ItemStack necklace = ForgeRegistries.ITEMS.getValue(new ResourceLocation("dream_relics", "astral_necklace")).getDefaultInstance();
        Cow cow = new Cow(EntityType.COW, level);
        cow.getAttribute(Attributes.ARMOR).setBaseValue(20);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        require(cow.getArmorValue() == 20 && cow.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 0, "Invalid target");
        float baseline = hit(p, cow, "bare");
        equip(p, "necklace", necklace);
        float single = hit(p, cow, "original");
        require(single > baseline, "The original necklace did not pierce armor");
        equip(p, "necklace", ItemStack.EMPTY);
        require(hit(p, cow, "originalRemoved") == baseline, "Original effect persisted after removal");
        ItemStack pair = craft(p, table, stack(0), necklace);
        for (String slot : List.of("necklace", "ring")) {
            equip(p, slot, pair);
            require(hit(p, cow, "fused-" + slot) == single, "Incorrect armor penetration in " + slot);
            equip(p, slot, ItemStack.EMPTY);
            require(hit(p, cow, "removed-" + slot) == baseline, "Removal did not restore baseline in " + slot);
        }
        cow.discard();
        LOG.info("IRON_FUSION astralArmorPenetrationSuite=PASS");
    }

    private static float hit(FakePlayer p, Cow cow, String state) {
        cow.setHealth(cow.getMaxHealth());
        cow.invulnerableTime = 0;
        float before = cow.getHealth();
        require(cow.hurt(p.damageSources().playerAttack(p), 10.0F), "Target refused the test hit");
        float damage = before - cow.getHealth();
        LOG.info("IRON_FUSION astral state={} targetArmor={} source=player_attack raw=10 actual={}", state, cow.getArmorValue(), damage);
        return damage;
    }

    private static void verifySpellbook(FakePlayer player, BlockPos table) {
        var id = new ResourceLocation("irons_spellbooks", "copper_spell_book");
        ItemStack book = ForgeRegistries.ITEMS.getValue(id).getDefaultInstance();
        var spell = SpellRegistry.FIREBOLT_SPELL.get();
        require(ISpellContainer.getOrCreate(book).addSpell(spell, 1, false, book),
                "Could not inscribe firebolt into the copper spell book");
        equip(player, "spellbook", book);
        var reference = spellList(player);
        require(reference.contains(spell.getSpellId()), "Standalone book is missing firebolt: " + reference);
        LOG.info("IRON_FUSION spellWheel single={} spells={}", id, reference);
        equip(player, "spellbook", ItemStack.EMPTY);
        ItemStack fused = craft(player, table, book, stack(0));
        boolean matches = true;
        for (String slot : List.of("spellbook", "ring")) {
            equip(player, slot, fused);
            var actual = spellList(player);
            LOG.info("IRON_FUSION spellWheel fusedSlot={} expected={} actual={}", slot, reference, actual);
            matches &= actual.equals(reference);
            equip(player, slot, ItemStack.EMPTY);
        }
        require(matches, "The spell selector lost a fused copper book spell");
    }

    private static List<String> spellList(FakePlayer player) {
        return new SpellSelectionManager(player).getAllSpells().stream()
                .map(choice -> choice.spellData.getSpell().getSpellId()).toList();
    }

    private static void checkState(FakePlayer player, Stats expected, String stage, Stats base) {
        Stats actual = Stats.read(player);
        require(actual.equals(expected), stage + " expected " + expected.changes(base) + ", actual " + actual.changes(base));
        LOG.info("IRON_FUSION stage={} {}", stage, actual.changes(base));
    }

    private static void tick(FakePlayer player) {
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
    }

    private static void equip(FakePlayer player, String slot, ItemStack item) {
        var stacks = CuriosApi.getCuriosInventory(player).resolve().orElseThrow()
                .getStacksHandler(slot).orElseThrow().getStacks();
        require(item.isEmpty() || stacks.isItemValid(0, item), "Slot refused " + item + " in " + slot);
        stacks.setStackInSlot(0, item);
        tick(player);
    }

    private static ItemStack stack(int index) {
        ResourceLocation id = new ResourceLocation(ITEMS.get(index));
        require(ForgeRegistries.ITEMS.containsKey(id), "Missing item " + id);
        return ForgeRegistries.ITEMS.getValue(id).getDefaultInstance();
    }

    private static List<String> order(ItemStack stack) {
        return FusionData.components(stack).stream().map(it -> ForgeRegistries.ITEMS.getKey(it.getItem()).toString()).toList();
    }

    private static ItemStack craft(FakePlayer player, BlockPos table, ItemStack left, ItemStack right) {
        var provider = player.level().getBlockState(table).getMenuProvider(player.level(), table);
        AbstractContainerMenu menu = provider.createMenu(1, player.getInventory(), player);
        require(menu instanceof StationMenu, "The block did not open the station menu");
        for (int i = 0; i < 2; i++) {
            menu.setCarried(i == 0 ? left : right);
            menu.clicked(i, 0, ClickType.PICKUP, player);
            require(menu.getCarried().isEmpty(), "Menu refused ingredient " + i);
        }
        require(menu.getSlot(2).hasItem(), "No server preview");
        menu.clicked(2, 0, ClickType.PICKUP, player);
        ItemStack taken = menu.getCarried();
        require(taken.is(InfiniteCurios.FUSED_CURIO.get()) && taken.getCount() == 1, "Wrong menu output");
        require(!menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem(), "Input/output duplication");
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(player);
        LOG.info("IRON_FUSION menuTake components={} inputsEmpty=true", order(taken));
        return taken;
    }

    private static void require(boolean passed, String detail) {
        if (!passed) throw new AssertionError(detail);
    }
}
