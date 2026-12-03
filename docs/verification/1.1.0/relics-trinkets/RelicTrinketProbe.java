package evidence.relictrinket;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import io.netty.buffer.Unpooled;
import it.hurts.sskirillss.relics.entities.RelicExperienceOrbEntity;
import it.hurts.sskirillss.relics.entities.ShockwaveEntity;
import it.hurts.sskirillss.relics.items.relics.base.IRelicItem;
import it.hurts.sskirillss.relics.items.relics.base.data.cast.misc.*;
import it.hurts.sskirillss.relics.network.packets.abilities.SpellCastPacket;
import it.hurts.sskirillss.relics.system.casts.abilities.AbilityReference;
import it.hurts.sskirillss.relics.utils.EntityUtils;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/** Production-Forge harness. All artifacts are equipped through physical Curios slots. */
@Mod("icc_relic_trinket_probe")
public class RelicTrinketProbe {
    private static final String[] IDS = {"relics:chorus_inhibitor", "relics:holy_locket",
            "nameless_trinkets:blindfold", "nameless_trinkets:experience_battery"};
    private static final String[] SLOTS = {"ring", "necklace", "head", "trinkets"};
    private final List<String> failures = new ArrayList<>();
    private boolean ran;
    private ServerLevel world;
    private FakePlayer player;
    private NetworkEvent.Context context;
    private final BlockPos station = new BlockPos(4, 20, 0);

    public RelicTrinketProbe() { MinecraftForge.EVENT_BUS.addListener(this::tick); }

    private void tick(TickEvent.ServerTickEvent event) {
        if (ran || event.phase != TickEvent.Phase.END) return;
        ran = true;
        try {
            world = event.getServer().overworld();
            world.setBlockAndUpdate(station, InfiniteCurios.STATION.get().defaultBlockState());
            player = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "CurioRelicProbe"));
            player.setPos(4, 20, 1);
            player.setGameMode(GameType.SURVIVAL);
            Connection conn = new Connection(PacketFlow.SERVERBOUND);
            var listener = new ServerGamePacketListenerImpl(event.getServer(), conn, player);
            conn.setListener(listener);
            var ctor = NetworkEvent.Context.class.getDeclaredConstructor(Connection.class, NetworkDirection.class, int.class);
            ctor.setAccessible(true);
            context = ctor.newInstance(conn, NetworkDirection.PLAY_TO_SERVER, 0);
            world.addNewPlayer(player);
            int[] all = {0, 1, 2, 3};
            run("all_raw", all, null, null);
            for (int i : all) run("single_" + i, new int[]{i}, null, null);
            for (String slot : SLOTS) {
                ItemStack fusion = craft(craft(item(0), item(1)), craft(item(2), item(3)));
                fusion = ItemStack.of(fusion.save(new CompoundTag()));
                run("four_" + slot, all, slot, fusion);
            }
            checksForCopies();
            impactAndMining();
            LogUtils.getLogger().info("RELIC_MATRIX_FINAL failures={}", failures);
        } catch (Throwable t) {
            LogUtils.getLogger().error("RELIC_MATRIX_ERROR", t);
        } finally { event.getServer().halt(false); }
    }

    private void run(String label, int[] children, String where, ItemStack fusion) {
        List<ItemStack> leaves = new ArrayList<>();
        if (fusion == null) {
            for (int i : children) {
                var s = item(i);
                if (!holder(SLOTS[i]).isItemValid(0, s)) throw new AssertionError("invalid raw " + SLOTS[i]);
                holder(SLOTS[i]).setStackInSlot(0, s);
                leaves.add(s);
            }
        } else {
            if (!holder(where).isItemValid(0, fusion)) throw new AssertionError("invalid fusion " + where);
            holder(where).setStackInSlot(0, fusion);
            leaves.addAll(FusionData.components(fusion));
        }
        update();
        boolean ring = Arrays.stream(children).anyMatch(i -> i == 0);
        boolean locket = Arrays.stream(children).anyMatch(i -> i == 1);
        boolean blind = Arrays.stream(children).anyMatch(i -> i == 2);
        boolean battery = Arrays.stream(children).anyMatch(i -> i == 3);
        boolean cancel = chorus();
        int drop = xpDrop();
        boolean invisible = player.isInvisible();
        var relics = RelicContainer.CURIOS.gatherRelics().apply(player);
        int playerList = EntityUtils.getEquippedRelics(player).size();
        var refs = RelicContainer.CURIOS.gatherAbilities().apply(player);
        var belief = refs.stream().filter(r -> r.getId().equals("belief")).findFirst();
        boolean cast = false;
        if (belief.isPresent()) {
            var target = belief.get().getSlot().gatherStack(player);
            sendCast(belief.get());
            cast = leaves.contains(target) && target.getOrCreateTag().contains("toggled") && !target.getTag().getBoolean("toggled");
        }
        int before = totalExperience(leaves);
        var type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("relics:relic_experience_orb"));
        net.minecraft.world.entity.Entity orb = type.create(world);
        orb.setPos(player.position());
        orb.tickCount = 16;
        ((RelicExperienceOrbEntity)orb).setExperience(4);
        orb.tick();
        int delta = totalExperience(leaves) - before;
        boolean pickup = orb.isRemoved();
        orb.discard();
        boolean saved = true;
        if (fusion != null) {
            List<ItemStack> loaded = FusionData.components(ItemStack.of(fusion.save(new CompoundTag())));
            saved = loaded.size() == leaves.size() && totalExperience(loaded) == totalExperience(leaves)
                    && loaded.get(1).getOrCreateTag().getBoolean("toggled") == leaves.get(1).getOrCreateTag().getBoolean("toggled");
        }
        int relicCount = (ring ? 1 : 0) + (locket ? 1 : 0);
        LogUtils.getLogger().info("RELIC_MATRIX row={} chorusCancel={} equippedLists={}/{} belief={} cast={} invisible={} mobXP={} orbPickup={} relicXP={} saved={}",
                label, cancel, playerList, relics.size(), belief.isPresent(), cast, invisible, drop, pickup, delta, saved);
        check(cancel == ring && playerList == relicCount && relics.size() == relicCount && cast == locket
                && invisible == blind && drop == (battery ? 25 : 10) && pickup == (relicCount > 0)
                && delta == (relicCount == 2 ? 5 : relicCount == 1 ? 4 : 0) && saved, label);
        if (fusion == null) for (int i : children) holder(SLOTS[i]).setStackInSlot(0, ItemStack.EMPTY);
        else holder(where).setStackInSlot(0, ItemStack.EMPTY);
        update();
        check(!chorus() && !player.isInvisible() && xpDrop() == 10 && RelicContainer.CURIOS.gatherAbilities().apply(player).isEmpty(), label + " removal");
        if (fusion != null && belief.isPresent()) {
            sendCast(belief.get());
            check(belief.get().getSlot().gatherStack(player).isEmpty(), label + " stale after takeoff");
        }
    }

    private void checksForCopies() {
        var holder = holder("necklace");
        var dual = craft(item(1),item(1));
        check(holder.isItemValid(0, dual), "duplicate lockets allowed");
        holder.setStackInSlot(0, dual);
        update();
        var refs = RelicContainer.CURIOS.gatherAbilities().apply(player).stream().filter(r -> r.getId().equals("belief")).toList();
        if (refs.size() != 2) { check(false, "duplicate references"); holder.setStackInSlot(0, ItemStack.EMPTY); update(); return; }
        var first = refs.get(0);
        var second = refs.get(1);
        sendCast(second);
        boolean separate = !first.equals(second) && first.getSlot().gatherStack(player) == FusionData.components(dual).get(0)
                && second.getSlot().gatherStack(player) == FusionData.components(dual).get(1)
                && !FusionData.components(dual).get(0).getOrCreateTag().contains("toggled")
                && FusionData.components(dual).get(1).getOrCreateTag().contains("toggled");
        FusionData.components(dual).get(0).shrink(1);
        var loaded = ItemStack.of(dual.save(new CompoundTag()));
        holder.setStackInSlot(0, loaded);
        var restored = new AbilityReference().deserializeNBT(second.serializeNBT());
        boolean saved = FusionData.components(loaded).size() == 1 && first.getSlot().gatherStack(player).isEmpty()
                && restored.getSlot().gatherStack(player) == FusionData.components(loaded).get(0);
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        boolean synced;
        try {
            wire.writeItem(loaded);
            var remoteCopy = wire.readItem();
            holder.setStackInSlot(0, remoteCopy);
            synced = FusionData.components(remoteCopy).size() == 1
                    && restored.getSlot().gatherStack(player) == FusionData.components(remoteCopy).get(0);
        } finally { wire.release(); }
        var replacement = craft(item(1),item(1));
        holder.setStackInSlot(0, replacement);
        update();
        sendCast(second);
        boolean stale = second.getSlot().gatherStack(player).isEmpty() && !FusionData.components(replacement).get(1).getOrCreateTag().contains("toggled");
        check(separate && saved && synced && stale, "duplicate identity and replaced");
        LogUtils.getLogger().info("RELIC_MATRIX_DUPLICATES twoReferences={} separateStates={} survivesEarlierConsumption={} synced={} staleRejected={}",
                refs.size(), separate, saved, synced, stale);
        holder.setStackInSlot(0, ItemStack.EMPTY);
        update();
    }

    private void sendCast(AbilityReference ref) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            new SpellCastPacket(CastType.INSTANTANEOUS, CastStage.START, ref.serializeNBT()).toBytes(buf);
            new SpellCastPacket(buf).handle(() -> context);
        } finally { buf.release(); }
    }

    private void impactAndMining() {
        var seed = stack("relics:ice_breaker");
        ((IRelicItem)seed.getItem()).getAbilityValue(seed, "sustainability", "modifier");
        var gloves = stack("nameless_trinkets:light_gloves");
        player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.25);
        double nativeKnockback = 0;
        for (String slot : List.of("raw", "feet", "hands", "trinkets")) {
            var boots = seed.copy();
            ItemStack combined = ItemStack.EMPTY;
            if (slot.equals("raw")) {
                holder("feet").setStackInSlot(0, boots);
                holder("hands").setStackInSlot(0, gloves.copy());
            } else {
                combined = craft(boots, gloves.copy());
                check(holder(slot).isItemValid(0, combined), "ice pair valid " + slot);
                holder(slot).setStackInSlot(0, combined);
                boots = FusionData.components(combined).get(0);
            }
            player.setPos(4.5, world.getMinBuildHeight()-1, 1.5);
            player.setOnGround(false);
            update();
            double kb = player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            if (slot.equals("raw")) nativeKnockback = kb;
            float under = mine();
            boolean underSky = world.canSeeSky(player.blockPosition());
            player.setPos(4.5, 32, 1.5);
            float outside = mine();
            var ref = RelicContainer.CURIOS.gatherAbilities().apply(player).stream().filter(r -> r.getId().equals("impact")).findFirst();
            ref.ifPresent(this::sendCast);
            boolean marked = boots.getOrCreateTag().contains("point");
            player.setDeltaMovement(0, 0, 0);
            update();
            boolean falling = player.getDeltaMovement().y < 0;
            player.setPos(4.5, 20, 1.5);
            player.setOnGround(true);
            update();
            var waves = world.getEntitiesOfClass(ShockwaveEntity.class, player.getBoundingBox().inflate(6));
            int spawned = waves.size();
            for (net.minecraft.world.entity.Entity wave : waves) wave.discard();
            int xp = ((IRelicItem)boots.getItem()).getExperience(boots);
            check(kb > 0.25 && Math.abs(kb-nativeKnockback)<0.000001 && !underSky && under == 2 && outside == 1
                    && marked && falling && !boots.getOrCreateTag().contains("point") && spawned == 1 && xp == 4, "ice pair " + slot);
            LogUtils.getLogger().info("RELIC_MATRIX_IMPACT slot={} knockback={} underSky={} digCovered={} digSky={} marked={} falling={} shockwaves={} relicXP={}",
                    slot, kb, underSky, under, outside, marked, falling, spawned, xp);
            if (slot.equals("raw")) { holder("feet").setStackInSlot(0, ItemStack.EMPTY); holder("hands").setStackInSlot(0, ItemStack.EMPTY); }
            else holder(slot).setStackInSlot(0, ItemStack.EMPTY);
            update();
            check(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0.25 && mine() == 1, "ice pair removal " + slot);
        }
        player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
    }

    private float mine() {
        var e = new PlayerEvent.BreakSpeed(player, Blocks.STONE.defaultBlockState(), 1, player.blockPosition());
        MinecraftForge.EVENT_BUS.post(e);
        return e.getNewSpeed();
    }

    private int totalExperience(List<ItemStack> leaves) {
        int total = 0;
        for (ItemStack s : leaves) if (s.getItem() instanceof IRelicItem relic) total += relic.getExperience(s);
        return total;
    }

    private boolean chorus() {
        var e = new EntityTeleportEvent.ChorusFruit(player, 4, 20, 1);
        return MinecraftForge.EVENT_BUS.post(e);
    }

    private int xpDrop() {
        var e = new LivingExperienceDropEvent(new Zombie(EntityType.ZOMBIE, world), player, 10);
        MinecraftForge.EVENT_BUS.post(e);
        return e.getDroppedExperience();
    }

    private void update() {
        player.tickCount++;
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
    }

    private ItemStack item(int idx) {
        return stack(IDS[idx]);
    }

    private ItemStack stack(String name) {
        return new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(new ResourceLocation(name))));
    }

    private IDynamicStackHandler holder(String slot) {
        return CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getStacksHandler(slot).orElseThrow().getStacks();
    }

    private ItemStack craft(ItemStack a, ItemStack b) {
        var menu = (StationMenu)world.getBlockState(station).getMenuProvider(world, station).createMenu(1, player.getInventory(), player);
        menu.getSlot(0).set(a); menu.getSlot(1).set(b);
        menu.clicked(2, 0, ClickType.PICKUP, player);
        ItemStack result = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(player);
        if (result.isEmpty()) throw new AssertionError("fusion refused");
        return result;
    }

    private void check(boolean value, String label) { if (!value) failures.add(label); }
}
