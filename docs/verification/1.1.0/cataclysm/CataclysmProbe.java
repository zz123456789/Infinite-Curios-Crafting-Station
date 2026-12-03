package dev.infinitecurios.verify;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import top.theillusivec4.curios.api.CuriosApi;

@Mod("icc_cataclysm_probe")
public final class CataclysmProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<String> SLOTS = List.of("hands", "feet", "talisman");
    private boolean ran;

    public CataclysmProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::test);
    }

    private void test(TickEvent.ServerTickEvent e) {
        if (ran || e.phase != TickEvent.Phase.END) return;
        ran = true;
        try {
            run(e.getServer().overworld());
        } catch (Throwable ex) {
            LOG.error("CAT_CHECK ERROR", ex);
        } finally {
            e.getServer().halt(false);
        }
    }

    private static FakePlayer player(ServerLevel level) {
        var p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CatCheck"));
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(0, 4, 0);
        return p;
    }

    private static void wear(FakePlayer p, String slot, ItemStack s) {
        var inv = CuriosApi.getCuriosInventory(p).resolve().orElseThrow();
        var worn = inv.getStacksHandler(slot).orElseThrow().getStacks();
        if (!s.isEmpty() && !worn.isItemValid(0, s)) throw new AssertionError("Rejected in " + slot);
        worn.setStackInSlot(0, s);
    }

    private static Item item(String name) {
        return Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(new ResourceLocation("cataclysm", name)));
    }

    private static MobEffect effect(String name) {
        return Objects.requireNonNull(ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("cataclysm", name)));
    }

    private record Effects(boolean powderSnow, boolean firstStunBlocked, boolean skullCooling,
                           boolean nextStunApplied, int brandsIn96Hits) {}

    private static Effects effects(FakePlayer p, ServerLevel level) {
        MobEffect stun = effect("stun");
        var skull = item("unbreakable_skull");
        p.removeEffect(stun);
        p.getCooldowns().removeCooldown(skull);
        boolean blocked = !p.addEffect(new MobEffectInstance(stun, 40), p) && !p.hasEffect(stun);
        boolean cooling = p.getCooldowns().isOnCooldown(skull);
        p.removeEffect(stun);
        p.addEffect(new MobEffectInstance(stun, 40), p);
        boolean nextApplied = p.hasEffect(stun);
        p.removeEffect(stun);
        MobEffect brand = effect("blazing_brand");
        Zombie target = Objects.requireNonNull(EntityType.ZOMBIE.create(level));
        int brands = 0;
        for (int i = 0; i < 96; i++) {
            target.removeEffect(brand);
            target.getRandom().setSeed(0x9e3779b97f4a7c15L * (i + 1));
            MinecraftForge.EVENT_BUS.post(new LivingHurtEvent(target, p.damageSources().playerAttack(p), 4));
            if (target.hasEffect(brand)) brands++;
        }
        return new Effects(PowderSnowBlock.canEntityWalkOnPowderSnow(p), blocked, cooling, nextApplied, brands);
    }

    private static ItemStack craft(FakePlayer p, ServerLevel world, BlockPos pos, ItemStack a, ItemStack b) {
        var menu = Objects.requireNonNull(world.getBlockState(pos).getMenuProvider(world, pos))
                .createMenu(1, p.getInventory(), p);
        for (int i = 0; i < 2; i++) {
            menu.setCarried(i == 0 ? a : b);
            menu.clicked(i, 0, ClickType.PICKUP, p);
        }
        menu.clicked(2, 0, ClickType.PICKUP, p);
        var result = menu.getCarried();
        if (!FusionData.isFused(result) || menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem()) throw new AssertionError("Craft failed");
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(p);
        return result;
    }

    private static void run(ServerLevel level) {
        var parts = List.of(item("blazing_grips"), item("sturdy_boots"), item("unbreakable_skull"));
        var originals = player(level);
        Effects empty = effects(originals, level);
        for (int i = 0; i < SLOTS.size(); i++) wear(originals, SLOTS.get(i), new ItemStack(parts.get(i)));
        Effects ref = effects(originals, level);
        LOG.info("CAT_CHECK version={} empty={} separate={}", ModList.get().getModContainerById("infinitecurios").orElseThrow().getModInfo().getVersion(), empty, ref);
        if (empty.powderSnow || empty.firstStunBlocked || empty.skullCooling || !empty.nextStunApplied || empty.brandsIn96Hits != 0
                || !ref.powderSnow || !ref.firstStunBlocked || !ref.skullCooling || !ref.nextStunApplied || ref.brandsIn96Hits <= 0)
            throw new AssertionError("Invalid native reference");
        var pos = new BlockPos(1, 4, 0);
        level.setBlockAndUpdate(pos, InfiniteCurios.STATION.get().defaultBlockState());
        var maker = player(level);
        var pair = craft(maker, level, pos, new ItemStack(parts.get(0)), new ItemStack(parts.get(1)));
        var three = craft(maker, level, pos, pair, new ItemStack(parts.get(2)));
        var saved = three.save(new CompoundTag());
        if (!FusionData.components(ItemStack.of(saved)).stream().map(ItemStack::getItem).toList().equals(parts))
            throw new AssertionError("Lost a component");
        boolean pass = true;
        for (String slot : SLOTS) {
            var p = player(level);
            wear(p, slot, ItemStack.of(saved.copy()));
            var fused = effects(p, level);
            wear(p, slot, ItemStack.EMPTY);
            var removed = effects(p, level);
            pass &= fused.equals(ref) && removed.equals(empty);
            LOG.info("CAT_CHECK slot={} fused={} removed={}", slot, fused, removed);
        }
        LOG.info("CAT_CHECK finished matches={}", pass);
    }
}
