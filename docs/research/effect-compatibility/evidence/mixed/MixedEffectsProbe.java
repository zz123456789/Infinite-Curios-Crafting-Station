package dev.infinitecurios.research;

import com.illusivesoulworks.elytraslot.ElytraSlotCommonMod;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.station.StationMenu;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import top.theillusivec4.caelus.api.CaelusApi;
import top.theillusivec4.curios.api.CuriosApi;

/** Standalone research fixture. Run the same binary both with and without the adapters. */
@Mod("icc_mixed_research")
public final class MixedEffectsProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos TABLE = new BlockPos(1, 20, 0);
    private static final String SPELL = "irons_spellbooks:firebolt";
    private static final List<String> SLOTS = List.of("charm", "back", "spellbook");
    private boolean ran;
    private int setupTicks;

    public MixedEffectsProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::runOnce);
    }

    private void runOnce(TickEvent.ServerTickEvent event) {
        if (ran || event.phase != TickEvent.Phase.END) return;
        ServerLevel level = event.getServer().overworld();
        if (setupTicks++ == 0) {
            level.setBlockAndUpdate(TABLE, InfiniteCurios.STATION.get().defaultBlockState());
            for (int x = -3; x <= 3; x++)
                for (int z = -3; z <= 3; z++)
                    level.setBlockAndUpdate(new BlockPos(x, 23, z), Blocks.STONE.defaultBlockState());
        }
        if (setupTicks < 40) return;
        ran = true;
        try {
            run(level);
        } catch (Throwable failure) {
            LOG.error("MIXED_RESEARCH probe error", failure);
        } finally {
            event.getServer().halt(false);
        }
    }

    private record Reading(int occupied, boolean night, float mining, boolean sourceFlight, String caelus, List<String> selectable) {
        boolean sameEffects(Reading other) {
            return night == other.night && Math.abs(mining - other.mining) < 0.0001f
                    && sourceFlight == other.sourceFlight && caelus.equals(other.caelus)
                    && selectable.equals(other.selectable);
        }
    }

    private static final class Wearer extends FakePlayer {
        Wearer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "MixedResearch"));
            setGameMode(GameType.SURVIVAL);
            setPos(0.5, 20, 0.5);
        }

        void advance(int count) {
            for (int i = 0; i < count; i++) {
                tickCount++;
                MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(this));
                MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, this));
                super.tickEffects();
            }
        }
    }

    private static void run(ServerLevel level) {
        LOG.info("MIXED_RESEARCH mods={}", ModList.get().getMods().stream().map(m -> m.getModId() + "@" + m.getVersion()).sorted().toList());
        Wearer reference = new Wearer(level);
        check(!level.canSeeSky(reference.blockPosition()), "Underground reference required");
        Reading empty = read(reference);
        ItemStack book = item("irons_spellbooks:copper_spell_book");
        check(ISpellContainer.getOrCreate(book).addSpell(SpellRegistry.FIREBOLT_SPELL.get(), 1, false, book), "Could not inscribe book");
        List<ItemStack> raw = List.of(item("enigmaticlegacy:mining_charm"), new ItemStack(Items.ELYTRA), book);
        for (int i = 0; i < SLOTS.size(); i++) wear(reference, SLOTS.get(i), raw.get(i).copy());
        Reading control = read(reference);
        LOG.info("MIXED_RESEARCH empty={} separate={}", empty, control);
        check(control.occupied == 3 && control.night && control.mining > empty.mining && control.sourceFlight
                && control.caelus.equals("ALLOW") && control.selectable.equals(List.of(SPELL)), "Bad original baseline");

        Wearer maker = new Wearer(level);
        ItemStack result = craft(maker, level, craft(maker, level, raw.get(0), raw.get(1)), raw.get(2));
        CompoundTag saved = result.save(new CompoundTag());
        LOG.info("MIXED_RESEARCH order={}", FusionData.components(ItemStack.of(saved)).stream()
                .map(s -> ForgeRegistries.ITEMS.getKey(s.getItem())).toList());
        boolean all = true;
        for (String slot : SLOTS) {
            Wearer player = new Wearer(level);
            wear(player, slot, ItemStack.of(saved.copy()));
            Reading equipped = read(player);
            wear(player, slot, ItemStack.EMPTY);
            // Preserve the source mod's normal effect expiry after removal.
            player.advance(340);
            Reading removed = read(player);
            boolean match = equipped.sameEffects(control) && equipped.occupied == 1;
            boolean cleared = removed.sameEffects(empty) && removed.occupied == 0;
            LOG.info("MIXED_RESEARCH slot={} equipped={} matches_separate={} removed={} matches_empty={}", slot, equipped, match, removed, cleared);
            all &= match && cleared;
        }
        LOG.info("MIXED_RESEARCH finished all_three_slots_match={}", all);
    }

    private static Reading read(Wearer player) {
        player.advance(4);
        var inv = CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getEquippedCurios();
        int occupied = 0;
        for (int i = 0; i < inv.getSlots(); i++) if (!inv.getStackInSlot(i).isEmpty()) occupied++;
        var breaking = new PlayerEvent.BreakSpeed(player, Blocks.STONE.defaultBlockState(), 1.0f, player.blockPosition());
        MinecraftForge.EVENT_BUS.post(breaking);
        return new Reading(occupied, player.hasEffect(MobEffects.NIGHT_VISION), breaking.getNewSpeed(),
                ElytraSlotCommonMod.canFly(player), CaelusApi.getInstance().canFallFly(player).name(),
                new SpellSelectionManager(player).getAllSpells().stream().map(e -> e.spellData.getSpell().getSpellId()).toList());
    }

    private static ItemStack craft(Wearer player, ServerLevel level, ItemStack left, ItemStack right) {
        var provider = Objects.requireNonNull(level.getBlockState(TABLE).getMenuProvider(level, TABLE));
        AbstractContainerMenu menu = provider.createMenu(1, player.getInventory(), player);
        check(menu instanceof StationMenu, "Wrong menu");
        for (int i = 0; i < 2; i++) {
            menu.setCarried(i == 0 ? left : right);
            menu.clicked(i, 0, ClickType.PICKUP, player);
            check(menu.getCarried().isEmpty(), "Rejected input " + i);
        }
        menu.clicked(2, 0, ClickType.PICKUP, player);
        ItemStack out = menu.getCarried();
        check(out.is(InfiniteCurios.FUSED_CURIO.get()) && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem(), "Craft failed");
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(player);
        return out;
    }

    private static void wear(Wearer player, String id, ItemStack stack) {
        var slot = CuriosApi.getCuriosInventory(player).resolve().orElseThrow().getStacksHandler(id).orElseThrow().getStacks();
        check(stack.isEmpty() || slot.isItemValid(0, stack), "Rejected in " + id);
        slot.setStackInSlot(0, stack);
    }

    private static ItemStack item(String id) {
        return Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id))).getDefaultInstance();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
