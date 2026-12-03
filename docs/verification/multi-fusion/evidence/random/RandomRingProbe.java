package evidence.random;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import java.util.UUID;
import net.minecraft.util.RandomSource;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

@Mod("icc_random_ring_probe")
public final class RandomRingProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos STATION = new BlockPos(1, 20, 0);
    private ProbePlayer player;
    private ItemStack raw, composite;
    private String id;
    private long nextRoll;
    private int ticks;
    private boolean done;

    public RandomRingProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            var level = event.getServer().overworld();
            if (ticks == 0) {
                level.setBlockAndUpdate(STATION, InfiniteCurios.STATION.get().defaultBlockState());
                player = new ProbePlayer(level);
                player.setGameMode(GameType.SURVIVAL);
                player.setPos(0.5, 20, 0.5);
                raw = item("random_ring");
                require(player.getActiveEffects().isEmpty() && !raw.hasTag(), "clean control");
                if (Boolean.getBoolean("icc.randomring.repeatFire")) {
                    // Replay the first run's effect without prepopulating either item NBT field.
                    var choices = ForgeRegistries.MOB_EFFECTS.getValues().stream().filter(e -> !e.isInstantenous()).toList();
                    int fire = choices.indexOf(MobEffects.FIRE_RESISTANCE);
                    require(fire >= 0, "fire resistance present");
                    long seed = 0;
                    while (RandomSource.create(seed).nextInt(choices.size()) != fire) seed++;
                    player.getRandom().setSeed(seed);
                    LOG.info("RANDOM_RING_PROBE_RNG fireReplay=true actorRngSeed={} choices={} rawHasTag={}", seed, choices.size(), raw.hasTag());
                }
                equip("ring", raw);
            }
            if (ticks == 5) slot("ring").setStackInSlot(0, ItemStack.EMPTY);
            if (ticks == 8) {
                var menu = (StationMenu) level.getBlockState(STATION).getMenuProvider(level, STATION)
                        .createMenu(1, player.getInventory(), player);
                menu.getSlot(0).set(raw);
                menu.getSlot(1).set(item("random_charm"));
                menu.clicked(2, 0, ClickType.PICKUP, player);
                require(!menu.getCarried().isEmpty() && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem(), "station result");
                composite = ItemStack.of(menu.getCarried().save(new CompoundTag()));
                menu.setCarried(ItemStack.EMPTY);
                menu.removed(player);
                require(FusionData.components(composite).size() == 2, "saved components");
                equip("ring", composite);
            }
            if (ticks == 12) slot("ring").setStackInSlot(0, ItemStack.EMPTY);
            if (ticks == 15) equip("charm", composite);
            if (ticks == 17) {
                require(slot("charm").getStackInSlot(0) == composite, "fusion still in charm slot");
                require(player.removeEffect(ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(id))), "cleansed active effect");
                check("fusion_held_effect_cleansed_before_tick", child(), false);
            }
            if (ticks == 20) slot("charm").setStackInSlot(0, ItemStack.EMPTY);
            player.tickCount++;
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
            if (ticks == 0) {
                id = raw.getOrCreateTag().getString("AllIsRandomAccessoryEffect");
                nextRoll = raw.getTag().getLong("AllIsRandomAccessoryNextRoll");
                require(!id.isBlank() && nextRoll - level.getGameTime() == 2400, "original native random roll");
                if (Boolean.getBoolean("icc.randomring.repeatFire")) require(id.equals("minecraft:fire_resistance"), "natural roll should reproduce fire resistance");
            }
            switch (ticks) {
                case 0 -> check("standalone_ring", raw, true);
                case 5 -> check("standalone_removed", raw, false);
                case 8 -> check("fusion_in_ring", child(), true);
                case 12 -> check("fusion_removed_ring", child(), false);
                case 15 -> check("fusion_in_charm", child(), true);
                case 17 -> check("fusion_held_after_one_living_tick", child(), true);
                case 20 -> check("fusion_removed_charm", child(), false);
                default -> { }
            }
            player.effectTick();
            if (ticks++ == 20) {
                done = true;
                LOG.info("RANDOM_RING_PROBE_PASS");
                player.discard();
                event.getServer().halt(false);
            }
        } catch (Throwable failure) {
            done = true;
            LOG.error("RANDOM_RING_PROBE_FAIL", failure);
            event.getServer().halt(false);
        }
    }

    private void check(String state, ItemStack source, boolean equipped) {
        require(source.getOrCreateTag().getString("AllIsRandomAccessoryEffect").equals(id)
                && source.getTag().getLong("AllIsRandomAccessoryNextRoll") == nextRoll, "source state " + state);
        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(id));
        var active = player.getEffect(effect);
        long now = player.level().getGameTime();
        LOG.info("RANDOM_RING_PROBE_SAMPLE state={} worldTick={} effect={} nextRoll={} remaining={} activeDuration={} amp={} activeCount={}",
                state, now, id, nextRoll, nextRoll-now, active == null ? 0 : active.getDuration(),
                active == null ? -1 : active.getAmplifier(), player.getActiveEffects().size());
        require(now < nextRoll && (active != null) == equipped, "effect presence " + state);
        if (equipped) require(active.getAmplifier() == 0 && Math.abs(active.getDuration() - (nextRoll-now)) <= 2,
                "effect duration/amplifier " + state);
    }

    private ItemStack child() { return FusionData.components(composite).get(0); }
    private void equip(String name, ItemStack stack) {
        var target = slot(name);
        require(target.isItemValid(0, stack), "slot eligibility " + name);
        target.setStackInSlot(0, stack);
    }
    private IDynamicStackHandler slot(String name) {
        return CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getStacksHandler(name).orElseThrow().getStacks();
    }
    private static ItemStack item(String name) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("all_is_random", name)));
    }
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static final class ProbePlayer extends FakePlayer {
        ProbePlayer(ServerLevel level) { super(level, new GameProfile(UUID.randomUUID(), "RandomProbe")); }
        void effectTick() { super.tickEffects(); }
    }
}
