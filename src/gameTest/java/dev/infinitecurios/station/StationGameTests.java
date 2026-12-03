package dev.infinitecurios.station;

import com.mojang.authlib.GameProfile;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(InfiniteCurios.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StationGameTests {
    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void networkQuotaKeepsIngredients(GameTestHelper helper) {
        helper.setBlock(STATION, InfiniteCurios.STATION.get());
        FakePlayer player = playerAtStation(helper, "StationQuota");
        StationMenu menu = open(helper, player);
        ItemStack ring = new ItemStack(Items.AMETHYST_SHARD);
        ItemStack necklace = new ItemStack(Items.PRISMARINE_CRYSTALS);
        ring.getOrCreateTag().putByteArray("state", new byte[1_100_000]);
        necklace.getOrCreateTag().putByteArray("state", new byte[1_100_000]);
        helper.assertTrue(roundTripsOverNetwork(ring) && roundTripsOverNetwork(necklace)
                        && !roundTripsOverNetwork(FusionData.combine(ring, necklace, player)),
                "The real item packet must accept each source and reject their combined share tag");
        menu.getSlot(0).set(ring);
        menu.getSlot(1).set(necklace);
        menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
        menu.clicked(2, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.isSyncLimitReached() && !menu.getSlot(2).hasItem()
                        && menu.getSlot(0).getItem() == ring && menu.getSlot(1).getItem() == necklace
                        && ring.getCount() == 1 && necklace.getCount() == 1 && menu.getCarried().isEmpty(),
                "An oversized preview must leave both sources intact and synchronize the error reason");
        menu.getSlot(1).set(new ItemStack(Items.PRISMARINE_CRYSTALS));
        helper.assertTrue(!menu.isSyncLimitReached() && menu.getSlot(2).hasItem(),
                "Replacing one source must clear the error and allow a legal large result");
        helper.succeed();
    }

    private static boolean roundTripsOverNetwork(ItemStack stack) {
        FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.writeItem(stack);
            return packet.readItem().is(stack.getItem());
        } catch (RuntimeException limitExceeded) {
            return false;
        } finally {
            packet.release();
        }
    }

    @GameTest(template = "empty")
    public static void previewTakeAndShiftCraft(GameTestHelper helper) {
        helper.setBlock(STATION, InfiniteCurios.STATION.get());
        FakePlayer player = playerAtStation(helper, "StationCrafter");
        StationMenu menu = open(helper, player);
        menu.setCarried(new ItemStack(Items.STICK));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().is(Items.STICK) && !menu.getSlot(0).hasItem(),
                "The input slot must reject ordinary items");
        menu.setCarried(ItemStack.EMPTY);

        player.getInventory().setItem(0, new ItemStack(Items.AMETHYST_SHARD, 3));
        player.getInventory().setItem(1, new ItemStack(Items.PRISMARINE_CRYSTALS, 3));
        menu.clicked(30, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(menu.getSlot(0).getItem().getCount() == 3 && !menu.getSlot(2).hasItem(),
                "Shift-click should fill the first input without creating a partial result");
        menu.clicked(31, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(menu.getSlot(1).getItem().getCount() == 3
                        && menu.getSlot(2).getItem().is(InfiniteCurios.FUSED_CURIO.get()),
                "A legal pair should show a preview without consuming either stack");

        menu.clicked(2, 1, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().is(InfiniteCurios.FUSED_CURIO.get())
                        && menu.getSlot(0).getItem().getCount() == 2 && menu.getSlot(1).getItem().getCount() == 2,
                "Right-clicking the result must consume exactly one from each side");
        menu.clicked(3, 0, ClickType.PICKUP, player);
        menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(player.getInventory().countItem(InfiniteCurios.FUSED_CURIO.get()) == 3
                        && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem(),
                "Shift-crafting must take both remaining pairs and stop when the inputs run out");
        menu.removed(player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blockedOutputAndIndependentSessions(GameTestHelper helper) {
        helper.setBlock(STATION, InfiniteCurios.STATION.get());
        FakePlayer first = playerAtStation(helper, "StationFirst");
        FakePlayer second = playerAtStation(helper, "StationSecond");
        StationMenu firstMenu = open(helper, first);
        StationMenu secondMenu = open(helper, second);
        firstMenu.getSlot(0).set(new ItemStack(Items.AMETHYST_SHARD));
        firstMenu.getSlot(1).set(new ItemStack(Items.PRISMARINE_CRYSTALS));
        secondMenu.getSlot(0).set(new ItemStack(Items.AMETHYST_SHARD, 4));
        helper.assertTrue(firstMenu.getSlot(2).hasItem() && !secondMenu.getSlot(2).hasItem(),
                "Two players at one station must see independent inputs and previews");
        for (int slot = 0; slot < 36; slot++) {
            first.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        firstMenu.clicked(2, 0, ClickType.QUICK_MOVE, first);
        helper.assertTrue(firstMenu.getSlot(0).hasItem() && firstMenu.getSlot(1).hasItem()
                        && firstMenu.getSlot(2).hasItem() && first.getInventory().countItem(InfiniteCurios.FUSED_CURIO.get()) == 0,
                "A full inventory must prevent shift-crafting without consuming ingredients");
        helper.setBlock(STATION, Blocks.AIR);
        helper.assertFalse(firstMenu.stillValid(first), "Breaking the block must invalidate the menu");
        first.getInventory().clearContent();
        firstMenu.removed(first);
        secondMenu.removed(second);
        helper.assertTrue(first.getInventory().countItem(Items.AMETHYST_SHARD) == 1
                        && first.getInventory().countItem(Items.PRISMARINE_CRYSTALS) == 1
                        && first.getInventory().countItem(InfiniteCurios.FUSED_CURIO.get()) == 0
                        && second.getInventory().countItem(Items.AMETHYST_SHARD) == 4,
                "Closing the menus must return each player's ingredients exactly once and discard the preview");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void mixedPlankRecipe(GameTestHelper helper) {
        FakePlayer player = playerAtStation(helper, "StationRecipe");
        var grid = new TransientCraftingContainer(player.inventoryMenu, 3, 3);
        Item[] ingredients = {
                Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.CHERRY_PLANKS,
                Items.MANGROVE_PLANKS, Items.NETHER_STAR, Items.ACACIA_PLANKS,
                Items.DARK_OAK_PLANKS, Items.CRIMSON_PLANKS, Items.WARPED_PLANKS
        };
        for (int i = 0; i < ingredients.length; i++) {
            grid.setItem(i, new ItemStack(ingredients[i]));
        }
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel());
        helper.assertTrue(recipe.isPresent(), "Eight mixed planks and a central nether star must match");
        ItemStack crafted = recipe.orElseThrow().assemble(grid, helper.getLevel().registryAccess());
        helper.assertTrue(crafted.is(InfiniteCurios.STATION_ITEM.get()) && crafted.getCount() == 1,
                "The recipe must yield exactly one station");
        grid.setItem(4, new ItemStack(Items.DIAMOND));
        helper.assertFalse(recipe.orElseThrow().matches(grid, helper.getLevel()),
                "Replacing the star must invalidate the station recipe");
        helper.succeed();
    }

    private static FakePlayer playerAtStation(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos pos = helper.absolutePos(STATION);
        player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        return player;
    }

    private static StationMenu open(GameTestHelper helper, FakePlayer player) {
        var provider = helper.getBlockState(STATION).getMenuProvider(helper.getLevel(), helper.absolutePos(STATION));
        return (StationMenu) provider.createMenu(1, player.getInventory(), player);
    }
}
