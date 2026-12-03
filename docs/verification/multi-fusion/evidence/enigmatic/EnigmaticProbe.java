package evidence.enigmatic;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.aizistral.enigmaticlegacy.handlers.SuperpositionHandler;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.mixin.CuriosUtilMixinHooks;

/** Isolated, server-only test companion. Never include in the distribution. */
@Mod("icc_enigmatic_probe")
public final class EnigmaticProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos STATION = new BlockPos(2, 20, 0);
    private static final String[] IDS = {"enigmaticlegacy:golden_ring", "enigmaticlegacy:mining_charm",
            "enigmaticaddons:quartz_ring", "enigmaticaddons:survivor_scroll"};
    private static final String[] SLOTS = {"ring", "charm", "ring", "scroll"};
    private boolean ran;
    private final List<String> failures = new ArrayList<>();

    public EnigmaticProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::start);
    }

    private void start(TickEvent.ServerTickEvent event) {
        if (ran || event.phase != TickEvent.Phase.END) return;
        ran = true;
        try {
            run(event.getServer().overworld());
            LOG.info("ENIGMATIC_PROBE_FINAL failures={}", failures);
        } catch (Throwable failure) {
            LOG.error("ENIGMATIC_PROBE_EXCEPTION", failure);
        } finally {
            event.getServer().halt(false);
        }
    }

    private void run(ServerLevel world) {
        world.setBlockAndUpdate(STATION, InfiniteCurios.STATION.get().defaultBlockState());
        // The mining charm requires an underground location without direct sky access.
        world.setBlockAndUpdate(new BlockPos(0, 23, 0), Blocks.STONE.defaultBlockState());
        var p = new ProbePlayer(world);
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(0.5, 20, 0.5);
        boolean unlocked = SuperpositionHandler.unlockSpecialSlot("scroll", p);
        LOG.info("ENIGMATIC_PROBE_SLOT_UNLOCK source=SuperpositionHandler.unlockSpecialSlot changed={} size={}",
                unlocked, slot(p, "scroll").getSlots());
        if (slot(p, "ring").getSlots() < 2) SuperpositionHandler.unlockSpecialSlot("ring", p);
        LOG.info("ENIGMATIC_PROBE_RINGS size={}", slot(p, "ring").getSlots());
        var blank = atHealth(p, 20);
        var blankLow = atHealth(p, 3);
        LOG.info("ENIGMATIC_PROBE_EMPTY full={} low={} canSeeSky={}", blank, blankLow, world.canSeeSky(p.blockPosition()));
        var full = new ArrayList<Reading>();
        var low = new ArrayList<Reading>();
        for (int i = 0; i < IDS.length; i++) {
            var raw = item(IDS[i]);
            var handler = slot(p, SLOTS[i]);
            need(handler.isItemValid(0, raw), "raw slot " + IDS[i]);
            handler.setStackInSlot(0, raw);
            full.add(atHealth(p, 20));
            low.add(atHealth(p, 3));
            handler.setStackInSlot(0, ItemStack.EMPTY);
            var removed = atHealth(p, 20);
            LOG.info("ENIGMATIC_PROBE_RAW item={} slot={} full={} low={} removed={}", IDS[i], SLOTS[i], full.get(i), low.get(i), removed);
            need(removed.closeTo(blank), "raw removal " + IDS[i]);
        }
        need(full.get(0).luck > blank.luck && full.get(0).piglin, "golden ring baseline");
        need(full.get(1).fortune > blank.fortune && full.get(1).reach > blank.reach && full.get(1).night, "mining charm baseline");
        need(full.get(2).armor > blank.armor, "quartz ring baseline");
        need(full.get(3).reach > blank.reach && low.get(3).attack > full.get(3).attack, "survivor scroll threshold baseline");
        var a = craft(world, p, item(IDS[0]), item(IDS[1]));
        var b = craft(world, p, item(IDS[2]), item(IDS[3]));
        var fused = craft(world, p, a, b);
        fused = ItemStack.of(fused.save(new CompoundTag()));
        var leaves = FusionData.components(fused).stream().map(s -> ForgeRegistries.ITEMS.getKey(s.getItem()).toString()).toList();
        need(leaves.equals(List.of(IDS)), "saved composition " + leaves);
        LOG.info("ENIGMATIC_PROBE_CRAFT crafts=3 leaves={}", leaves);
        compare(p, "legacy_pair", a, List.of(0, 1), List.of("ring", "charm"), blank);
        compare(p, "addon_pair", b, List.of(2, 3), List.of("ring", "scroll"), blank);
        compare(p, "four_sources", fused, List.of(0, 1, 2, 3), List.of("ring", "charm", "scroll"), blank);
        p.discard();
    }

    private void compare(ProbePlayer p, String group, ItemStack fusion, List<Integer> children, List<String> destinations, Reading blank) {
        int ringIndex = 0;
        for (int leaf : children) {
            var nativeSlot = slot(p, SLOTS[leaf]);
            int i = SLOTS[leaf].equals("ring") ? ringIndex++ : 0;
            need(nativeSlot.isItemValid(i, item(IDS[leaf])), "native group eligibility " + IDS[leaf]);
            nativeSlot.setStackInSlot(i, item(IDS[leaf]));
        }
        var nativeFull = atHealth(p, 20);
        var nativeLow = atHealth(p, 3);
        ringIndex = 0;
        for (int leaf : children) {
            slot(p, SLOTS[leaf]).setStackInSlot(SLOTS[leaf].equals("ring") ? ringIndex++ : 0, ItemStack.EMPTY);
        }
        var nativeRemoved = atHealth(p, 20);
        LOG.info("ENIGMATIC_PROBE_SEPARATE group={} full={} low={} removed={}", group, nativeFull, nativeLow, nativeRemoved);
        need(nativeRemoved.closeTo(blank), "native group removal " + group);
        for (String id : destinations) {
            var holder = slot(p, id);
            boolean allowed = holder.isItemValid(0, fusion);
            LOG.info("ENIGMATIC_PROBE_VALID group={} slot={} accepted={}", group, id, allowed);
            need(allowed, "slot refused " + id);
            if (!allowed) continue;
            holder.setStackInSlot(0, fusion);
            var actual = atHealth(p, 20);
            var actualLow = atHealth(p, 3);
            var healed = atHealth(p, 20);
            var inv = CuriosApi.getCuriosInventory(p).resolve().orElseThrow();
            var logical = new ArrayList<String>();
            var legacyFinds = new ArrayList<Boolean>();
            for (int leaf : children) {
                var item = item(IDS[leaf]).getItem();
                logical.add(inv.findFirstCurio(item).orElseThrow().slotContext().identifier());
                legacyFinds.add(SuperpositionHandler.hasCurio(p, item));
            }
            need(logical.equals(children.stream().map(i -> SLOTS[i]).toList()), "logical contexts " + id + logical);
            int count = 0;
            var physical = inv.getEquippedCurios();
            for (int i = 0; i < physical.getSlots(); i++) if (!physical.getStackInSlot(i).isEmpty()) count++;
            need(count == 1, "physical count " + id);
            holder.setStackInSlot(0, ItemStack.EMPTY);
            var removed = atHealth(p, 20);
            LOG.info("ENIGMATIC_PROBE_FUSED group={} slot={} physical={} logical={} legacyHas={} full={} low={} healed={} removed={}",
                    group, id, count, logical, legacyFinds, actual, actualLow, healed, removed);
            need(actual.closeTo(nativeFull), "combined full " + group + " " + id);
            need(actualLow.closeTo(nativeLow), "combined low " + group + " " + id);
            need(healed.closeTo(actual), "health recovery " + id);
            need(removed.closeTo(blank), "removal " + id);
        }
    }

    private static ItemStack craft(ServerLevel world, FakePlayer p, ItemStack lhs, ItemStack rhs) {
        var provider = world.getBlockState(STATION).getMenuProvider(world, STATION);
        StationMenu menu = (StationMenu) provider.createMenu(1, p.getInventory(), p);
        menu.getSlot(0).set(lhs.copy());
        menu.getSlot(1).set(rhs.copy());
        menu.clicked(2, 0, ClickType.PICKUP, p);
        var result = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        if (result.isEmpty() || menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem()) throw new AssertionError("station craft refused");
        menu.removed(p);
        return result;
    }

    private static final class ProbePlayer extends FakePlayer {
        ProbePlayer(ServerLevel world) {
            super(world, new GameProfile(UUID.randomUUID(), "RelicProbe"));
        }

        void effectTick() { super.tickEffects(); }
    }

    private static Reading atHealth(ProbePlayer p, int hp) {
        p.setHealth(hp);
        // Exercise the same Curios living tick as an equipped player, including the next-tick stable state.
        for (int i = 0; i < 3; i++) {
            p.tickCount++;
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(p));
            p.effectTick();
        }
        var speed = new PlayerEvent.BreakSpeed(p, Blocks.STONE.defaultBlockState(), 1.0f, p.blockPosition());
        MinecraftForge.EVENT_BUS.post(speed);
        var magic = new LivingDamageEvent(p, p.damageSources().magic(), 10.0f);
        MinecraftForge.EVENT_BUS.post(magic);
        return new Reading(p.getAttributeValue(Attributes.LUCK), p.getAttributeValue(ForgeMod.BLOCK_REACH.get()),
                CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getFortuneLevel(null),
                p.getAttributeValue(Attributes.ARMOR), p.getAttributeValue(Attributes.ATTACK_DAMAGE),
                p.getAttributeValue(Attributes.ARMOR_TOUGHNESS), speed.getNewSpeed(), magic.getAmount(), p.hasEffect(MobEffects.NIGHT_VISION),
                CuriosUtilMixinHooks.canNeutralizePiglins(p));
    }

    private record Reading(double luck, double reach, double fortune, double armor, double attack,
                           double toughness, double mine, double magicEvent, boolean night, boolean piglin) {
        boolean closeTo(Reading b) {
            return Math.abs(luck-b.luck)<0.001 && Math.abs(reach-b.reach)<0.001 && Math.abs(fortune-b.fortune)<0.001
                    && Math.abs(armor-b.armor)<0.001 && Math.abs(attack-b.attack)<0.001 && Math.abs(toughness-b.toughness)<0.001
                    && Math.abs(mine-b.mine)<0.001 && Math.abs(magicEvent-b.magicEvent)<0.001 && night==b.night && piglin==b.piglin;
        }

        public String toString() {
            return String.format(Locale.ROOT, "[luck=%.2f reach=%.2f fortune=%.0f armor=%.2f attack=%.2f toughness=%.2f dig=%.2f magic=%.2f night=%s piglin=%s]",
                    luck,reach,fortune,armor,attack,toughness,mine,magicEvent,night,piglin);
        }
    }

    private static ItemStack item(String key) {
        var id = new ResourceLocation(key);
        if (!ForgeRegistries.ITEMS.containsKey(id)) throw new AssertionError(key);
        return new ItemStack(ForgeRegistries.ITEMS.getValue(id));
    }

    private static IDynamicStackHandler slot(FakePlayer p, String id) {
        return CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getStacksHandler(id).orElseThrow().getStacks();
    }

    private void need(boolean ok, String description) {
        if (!ok) failures.add(description);
    }
}
