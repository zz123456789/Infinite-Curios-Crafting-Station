package dev.infinitecurios.probe;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.illusivesoulworks.elytraslot.ElytraSlotCommonMod;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import io.netty.buffer.Unpooled;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import top.theillusivec4.caelus.api.CaelusApi;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/** Isolated test mod, loaded only in the production-mapped verification server. */
@Mod("icc_wearable_probe")
public final class WearableProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos STATION = new BlockPos(0, 75, 0);
    private boolean ran;

    public WearableProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::test);
    }

    private void test(TickEvent.ServerTickEvent event) {
        if (ran || event.phase != TickEvent.Phase.END) return;
        ran = true;
        try {
            run(event.getServer().overworld());
            LOG.info("WEARABLE_PROBE Finished all measurements");
        } catch (Throwable failure) {
            LOG.error("WEARABLE_PROBE Harness failure", failure);
        } finally {
            event.getServer().halt(false);
        }
    }

    private static void run(ServerLevel level) {
        level.setBlockAndUpdate(STATION, InfiniteCurios.STATION.get().defaultBlockState());
        Item water = item("ringsofascension:ring_water_breathing");
        Item fire = item("ringsofascension:ring_fire_resistance");
        FakePlayer crafter = player(level);
        var provider = level.getBlockState(STATION).getMenuProvider(level, STATION);
        StationMenu menu = (StationMenu) Objects.requireNonNull(provider).createMenu(1, crafter.getInventory(), crafter);
        var plain = player(level);
        LOG.info("WEARABLE_PROBE baseline empty glide={} water={} fire={}", glide(plain),
                plain.hasEffect(MobEffects.WATER_BREATHING), plain.hasEffect(MobEffects.FIRE_RESISTANCE));
        for (Item ring : List.of(water, fire)) {
            var wearer = player(level);
            var ringSlot = slot(wearer, "ring");
            wear(wearer, ringSlot, new ItemStack(ring));
            var effect = ring == water ? MobEffects.WATER_BREATHING : MobEffects.FIRE_RESISTANCE;
            boolean active = wearer.hasEffect(effect);
            wear(wearer, ringSlot, ItemStack.EMPTY);
            LOG.info("WEARABLE_PROBE single {} active={} removed={}", ForgeRegistries.ITEMS.getKey(ring), active, !wearer.hasEffect(effect));
            check(active && !wearer.hasEffect(effect), "Single ring baseline failed");
        }
        var pilot = player(level);
        var back = slot(pilot, "back");
        wear(pilot, back, new ItemStack(Items.ELYTRA));
        boolean singlesFly = glide(pilot);
        LOG.info("WEARABLE_PROBE raw elytra source_lookup={} caelus={} ", ElytraSlotCommonMod.canFly(pilot), CaelusApi.getInstance().canFallFly(pilot));
        wear(pilot, back, ItemStack.EMPTY);
        boolean removedFly = glide(pilot);
        LOG.info("WEARABLE_PROBE single elytra source_and_caelus_allow={} after_removal={}", singlesFly, removedFly);
        check(singlesFly && !removedFly, "Single elytra baseline failed");

        var survivor = player(level);
        var charm = slot(survivor, "charm");
        wear(survivor, charm, new ItemStack(Items.TOTEM_OF_UNDYING));
        boolean saved = lethalFall(survivor);
        LOG.info("WEARABLE_PROBE single totem saved={} health={} charm_slot_empty={}", saved, survivor.getHealth(), charm.getStackInSlot(0).isEmpty());
        check(saved && charm.getStackInSlot(0).isEmpty(), "Single totem baseline failed");

        ItemStack a = craft(menu, crafter, new ItemStack(water), new ItemStack(Items.ELYTRA));
        for (String id : List.of("ring", "back")) {
            var wearer = player(level);
            wear(wearer, slot(wearer, id), a.copy());
            LOG.info("WEARABLE_PROBE first_pair slot={} source_lookup={} caelus={} water={}", id,
                    ElytraSlotCommonMod.canFly(wearer), CaelusApi.getInstance().canFallFly(wearer), wearer.hasEffect(MobEffects.WATER_BREATHING));
        }
        ItemStack b = craft(menu, crafter, new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(fire));
        ItemStack four = craft(menu, crafter, a, b);
        check(FusionData.components(four).stream().map(ItemStack::getItem).toList()
                .equals(List.of(water, Items.ELYTRA, Items.TOTEM_OF_UNDYING, fire)), "Wrong nested leaf order");
        for (String id : List.of("ring", "back", "charm")) {
            var wearer = player(level);
            var equipment = slot(wearer, id);
            wear(wearer, equipment, four.copy());
            boolean waterEffect = wearer.hasEffect(MobEffects.WATER_BREATHING);
            boolean fireEffect = wearer.hasEffect(MobEffects.FIRE_RESISTANCE);
            boolean fusedFly = glide(wearer);
            LOG.info("WEARABLE_PROBE four_elytra slot={} source_lookup={} caelus={}", id,
                    ElytraSlotCommonMod.canFly(wearer), CaelusApi.getInstance().canFallFly(wearer));
            wear(wearer, equipment, ItemStack.EMPTY);
            boolean clean = !wearer.hasEffect(MobEffects.WATER_BREATHING) && !wearer.hasEffect(MobEffects.FIRE_RESISTANCE) && !glide(wearer);
            wear(wearer, equipment, four.copy());
            boolean fusedSaved = lethalFall(wearer);
            var survivors = FusionData.components(equipment.getStackInSlot(0)).stream().map(ItemStack::getItem).toList();
            boolean othersIntact = survivors.equals(List.of(water, Items.ELYTRA, fire));
            LOG.info("WEARABLE_PROBE four slot={} water={} fire={} source_and_caelus_allow={} remove_clean={} totem_saved={} hp={} remaining={} other_three_intact={}",
                    id, waterEffect, fireEffect, fusedFly, clean, fusedSaved, wearer.getHealth(), survivors.size(), othersIntact);
        }
        stress(menu, crafter, water, fire);
    }

    private static void stress(StationMenu menu, FakePlayer p, Item water, Item fire) {
        ItemStack linear = indexed(water, 0);
        for (int i = 1; i < 32; i++) linear = craft(menu, p, linear, indexed(i % 2 == 0 ? water : fire, i));
        checkRoundTrip(linear, 32, water, fire);
        LOG.info("WEARABLE_PROBE linear rounds=31 leaves=32 order=OK data=OK item_packet=OK");
        List<ItemStack> level = new ArrayList<>();
        for (int i = 0; i < 256; i++) level.add(indexed(i % 2 == 0 ? water : fire, i));
        int crafts = 0;
        int depth = 0;
        while (level.size() > 1) {
            List<ItemStack> next = new ArrayList<>();
            for (int i = 0; i < level.size(); i += 2) {
                next.add(craft(menu, p, level.get(i), level.get(i + 1)));
                crafts++;
            }
            level = next;
            depth++;
        }
        checkRoundTrip(level.get(0), 256, water, fire);
        try {
            NbtIo.writeCompressed(level.get(0).save(new CompoundTag()), new File("256-leaves.nbt"));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        LOG.info("WEARABLE_PROBE balanced levels={} actual_crafts={} leaves=256 order=OK data=OK item_packet=OK", depth, crafts);
    }

    private static ItemStack indexed(Item item, int i) {
        var stack = new ItemStack(item);
        stack.getOrCreateTag().putInt("TestSourceIndex", i);
        return stack;
    }

    private static void checkRoundTrip(ItemStack stack, int count, Item water, Item fire) {
        var disk = ItemStack.of(stack.save(new CompoundTag()));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeItem(disk);
            List<ItemStack> parts = FusionData.components(buf.readItem());
            check(parts.size() == count, "Incorrect source count");
            for (int i = 0; i < count; i++) {
                var part = parts.get(i);
                check(part.getCount() == 1 && part.is(i % 2 == 0 ? water : fire)
                        && part.getOrCreateTag().contains("TestSourceIndex")
                        && part.getOrCreateTag().getInt("TestSourceIndex") == i, "Lost original at index " + i);
            }
        } finally {
            buf.release();
        }
    }

    private static ItemStack craft(AbstractContainerMenu menu, FakePlayer player, ItemStack left, ItemStack right) {
        check(menu.getCarried().isEmpty() && menu.getSlot(0).mayPlace(left) && menu.getSlot(1).mayPlace(right), "Invalid ingredients or cursor");
        menu.getSlot(0).set(left);
        menu.getSlot(1).set(right);
        check(menu.getSlot(2).hasItem(), "No preview");
        menu.clicked(2, 0, ClickType.PICKUP, player);
        ItemStack made = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        check(FusionData.isFused(made) && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem(), "Unexpected consumption");
        return made;
    }

    private static FakePlayer player(ServerLevel level) {
        var p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "FusionProbe")) {
            @Override public boolean isInvulnerableTo(DamageSource source) { return false; }
        };
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(STATION.getX() + .5, STATION.getY() + 1, STATION.getZ() + .5);
        return p;
    }

    private static boolean glide(FakePlayer p) {
        p.setOnGround(false);
        return ElytraSlotCommonMod.canFly(p) && CaelusApi.getInstance().canFly(p);
    }

    private static boolean lethalFall(FakePlayer p) {
        p.setHealth(20);
        p.invulnerableTime = 0;
        boolean hit = p.hurt(p.damageSources().fall(), 100);
        return hit && p.isAlive() && p.getHealth() == 1 && p.hasEffect(MobEffects.REGENERATION);
    }

    private static Item item(String id) {
        return Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id)));
    }

    private static IDynamicStackHandler slot(FakePlayer p, String id) {
        return CuriosApi.getCuriosInventory(p).resolve().orElseThrow().getStacksHandler(id).orElseThrow().getStacks();
    }

    private static void wear(FakePlayer wearer, IDynamicStackHandler slot, ItemStack stack) {
        check(stack.isEmpty() || slot.isItemValid(0, stack), "Curios refused stack " + stack);
        slot.setStackInSlot(0, stack);
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(wearer));
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(wearer));
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, wearer));
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }
}
