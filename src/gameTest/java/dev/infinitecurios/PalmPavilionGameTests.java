package dev.infinitecurios;

import com.mojang.authlib.GameProfile;
import dev.infinitecurios.fusion.FusionData;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;

/** Exercises the external mod's own LivingDamageEvent handler when its dev jar is installed. */
@GameTestHolder(InfiniteCurios.MOD_ID)
public final class PalmPavilionGameTests {
    private static final String ACCESSORIES_MOD = "potentially_useful_accessories";

    @GameTestGenerator
    public static List<TestFunction> generate() {
        if (!ModList.get().isLoaded(ACCESSORIES_MOD)) return List.of();
        return List.of(new TestFunction("defaultBatch", "palmpavilion.crossslotdamage",
                "infinitecurios:empty", 100, 0, true, PalmPavilionGameTests::crossSlotDamage));
    }

    private static void crossSlotDamage(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "PavilionFusion")) {
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return false;
            }
        };
        player.setGameMode(GameType.SURVIVAL);
        BlockPos spawn = helper.absolutePos(new BlockPos(1, 1, 1));
        player.setRespawnPosition(Level.OVERWORLD, spawn, 0, true, false);
        player.setPos(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
        var inventory = CuriosApi.getCuriosInventory(player).resolve().orElseThrow();
        var hands = inventory.getStacksHandler("hands").orElseThrow().getStacks();
        var pavilionId = new ResourceLocation(ACCESSORIES_MOD, "palm_pavilion");
        var original = new ItemStack(ForgeRegistries.ITEMS.getValue(pavilionId));
        helper.assertTrue(hands.isItemValid(0, original), "The external item must fit its own hand slot");
        checkDamage(helper, player, 10, "Unequipped baseline");
        hands.setStackInSlot(0, original);
        checkDamage(helper, player, 6, "Unfused pavilion near spawn");
        hands.setStackInSlot(0, ItemStack.EMPTY);

        ItemStack fused = FusionData.combine(original, new ItemStack(Items.AMETHYST_SHARD), player);
        for (String slot : List.of("hands", "ring")) {
            var handler = inventory.getStacksHandler(slot).orElseThrow().getStacks();
            helper.assertTrue(handler.isItemValid(0, fused), "Cannot equip the fused pavilion in " + slot);
            handler.setStackInSlot(0, fused);
            player.setPos(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
            checkDamage(helper, player, 6, "Fused pavilion in " + slot + " near spawn");
            player.setPos(spawn.getX() + 100.5, spawn.getY(), spawn.getZ() + 0.5);
            checkDamage(helper, player, 10, "Fused pavilion in " + slot + " at 100 blocks");
            player.setPos(spawn.getX() + 257.5, spawn.getY(), spawn.getZ() + 0.5);
            checkDamage(helper, player, 11, "Fused pavilion in " + slot + " at 257 blocks");
            handler.setStackInSlot(0, ItemStack.EMPTY);
            checkDamage(helper, player, 10, "Removal from " + slot + " must clear the damage penalty");
        }
        player.discard();
        helper.succeed();
    }

    private static void checkDamage(GameTestHelper helper, FakePlayer player, float expected, String label) {
        player.setHealth(20.0F);
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().genericKill(), 10.0F);
        float actual = 20.0F - player.getHealth();
        helper.assertTrue(Math.abs(expected - actual) < 0.001F,
                label + " expected " + expected + " damage, got " + actual);
    }
}
