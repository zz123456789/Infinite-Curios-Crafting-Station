package dev.infinitecurios;

import com.mojang.authlib.GameProfile;
import dev.infinitecurios.fusion.FusionData;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

@GameTestHolder(InfiniteCurios.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FusionGameTests {
    private static final ResourceLocation PENDANT = new ResourceLocation(InfiniteCurios.MOD_ID, "test_pendant");

    @Mod.EventBusSubscriber(modid = InfiniteCurios.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class FixtureRegistration {
        @SubscribeEvent
        public static void register(RegisterEvent event) {
            event.register(ForgeRegistries.Keys.ITEMS, PENDANT, TestPendant::new);
        }
    }

    private static final class TestPendant extends Item implements ICurioItem {
        TestPendant() { super(new Item.Properties()); }

        @Override
        public void curioTick(SlotContext context, ItemStack stack) {
            if (context.identifier().equals("necklace")) {
                stack.getOrCreateTag().putInt("testTicks", stack.getOrCreateTag().getInt("testTicks") + 1);
            }
        }

        @Override
        public void onEquip(SlotContext context, ItemStack previous, ItemStack stack) {
            context.entity().getPersistentData().putBoolean("testEquipped", true);
        }

        @Override
        public void onUnequip(SlotContext context, ItemStack next, ItemStack stack) {
            context.entity().getPersistentData().putBoolean("testEquipped", false);
        }
    }

    private static FakePlayer player(GameTestHelper helper) {
        return new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "CurioTester"));
    }

    @GameTest(template = "empty")
    public static void orderedRoundTrip(GameTestHelper helper) {
        var player = player(helper);
        var ring = new ItemStack(Items.AMETHYST_SHARD, 4);
        var necklace = new ItemStack(Items.PRISMARINE_CRYSTALS);
        var first = FusionData.combine(ring, necklace, player);
        ring.getOrCreateTag().putString("owner", "second pair");
        var second = FusionData.combine(necklace, ring, player);
        var result = FusionData.combine(first, second, player);
        List<ItemStack> parts = FusionData.components(ItemStack.of(result.save(new CompoundTag())));
        helper.assertTrue(parts.size() == 4 && parts.get(0).is(Items.AMETHYST_SHARD)
                && parts.get(1).is(Items.PRISMARINE_CRYSTALS) && parts.get(2).is(Items.PRISMARINE_CRYSTALS)
                && parts.get(3).is(Items.AMETHYST_SHARD), "Both branches must flatten in ingredient order");
        helper.assertTrue(parts.stream().allMatch(part -> part.getCount() == 1)
                && parts.get(0).getTag() == null && parts.get(3).getTag().getString("owner").equals("second pair")
                && ring.getCount() == 4, "Each original must retain its own data and a single count");
        helper.assertTrue(FusionData.combine(ring, new ItemStack(Items.DIRT), player).isEmpty(),
                "Ordinary blocks cannot be used as accessories");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void repeatedFusionAndPacket(GameTestHelper helper) {
        var player = player(helper);
        ItemStack ring = new ItemStack(Items.AMETHYST_SHARD);
        ring.getOrCreateTag().putString("inscription", "left");
        ItemStack result = FusionData.combine(ring, new ItemStack(Items.PRISMARINE_CRYSTALS), player);
        for (int generation = 0; generation < 6; generation++) {
            result = FusionData.combine(result, result.copy(), player);
        }
        FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.writeItem(result);
            List<ItemStack> received = FusionData.components(packet.readItem());
            helper.assertTrue(received.size() == 128, "The client item packet must contain every leaf");
            for (int i = 0; i < received.size(); i += 2) {
                helper.assertTrue(received.get(i).is(Items.AMETHYST_SHARD)
                        && "left".equals(received.get(i).getOrCreateTag().getString("inscription"))
                        && received.get(i + 1).is(Items.PRISMARINE_CRYSTALS),
                        "The client must receive the original order and item data");
            }
        } finally {
            packet.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void persistedEquipment(GameTestHelper helper) {
        var original = player(helper);
        var ring = new ItemStack(Items.AMETHYST_SHARD);
        CuriosApi.addModifier(ring, Attributes.ARMOR, "ring", UUID.randomUUID(),
                2, AttributeModifier.Operation.ADDITION, "ring");
        var pendant = new ItemStack(Items.PRISMARINE_CRYSTALS);
        pendant.getOrCreateTag().putInt("charges", 7);
        var physical = CuriosApi.getCuriosInventory(original).resolve().orElseThrow()
                .getStacksHandler("necklace").orElseThrow().getStacks();
        physical.setStackInSlot(0, FusionData.combine(ring, pendant, original));
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(original));
        CompoundTag saved = original.saveWithoutId(new CompoundTag());

        var restored = new FakePlayer(helper.getLevel(), original.getGameProfile());
        restored.load(saved);
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(restored));
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(restored));
        var equipment = CuriosApi.getCuriosInventory(restored).resolve().orElseThrow();
        var stack = equipment.getStacksHandler("necklace").orElseThrow().getStacks().getStackInSlot(0);
        helper.assertTrue(FusionData.components(stack).size() == 2
                        && equipment.findFirstCurio(Items.PRISMARINE_CRYSTALS).orElseThrow()
                        .stack().getOrCreateTag().getInt("charges") == 7,
                "Player save data must restore both leaves and their own state");
        helper.assertTrue(restored.getInventory().isEmpty() && restored.getAttributeValue(Attributes.ARMOR) == 2,
                "A full player reload must not duplicate inventory contents or attribute modifiers");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unionAttributesAndQueries(GameTestHelper helper) {
        var player = player(helper);
        var ring = new ItemStack(Items.AMETHYST_SHARD);
        var necklace = new ItemStack(Items.PRISMARINE_CRYSTALS);
        UUID sourceId = UUID.randomUUID();
        CuriosApi.addModifier(ring, Attributes.ARMOR, "ring", sourceId, 2, AttributeModifier.Operation.ADDITION, "ring");
        CuriosApi.addModifier(necklace, Attributes.ARMOR, "pendant", sourceId, 3, AttributeModifier.Operation.ADDITION, "necklace");
        var result = FusionData.combine(ring, necklace, player);
        var inventory = CuriosApi.getCuriosInventory(player).resolve().orElseThrow();
        helper.assertTrue(CuriosApi.getItemStackSlots(result, player).keySet().containsAll(Set.of("ring", "necklace"))
                && !inventory.getStacksHandler("head").orElseThrow().getStacks().isItemValid(0, result),
                "The physical slot accepts the union of the two originals");
        for (String slot : List.of("ring", "necklace")) {
            var handler = inventory.getStacksHandler(slot).orElseThrow().getStacks();
            helper.assertTrue(handler.isItemValid(0, result), "Cannot equip result in " + slot);
            handler.setStackInSlot(0, result);
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
            helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.ARMOR) - 5.0) < 0.001,
                    "Both slot-specific attribute modifiers must apply in " + slot);
            var matches = inventory.findCurios(Items.PRISMARINE_CRYSTALS);
            helper.assertTrue(matches.size() == 1 && matches.get(0).slotContext().identifier().equals("necklace")
                    && inventory.findFirstCurio(stack -> stack.is(Items.AMETHYST_SHARD)).isPresent(),
                    "Third-party Curios searches must see the original items and their logical slots");
            handler.setStackInSlot(0, ItemStack.EMPTY);
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
            helper.assertTrue(player.getAttributeValue(Attributes.ARMOR) == 0, "Unequipping must remove both modifiers");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void statefulCallbacks(GameTestHelper helper) {
        var player = player(helper);
        var input = new ItemStack(ForgeRegistries.ITEMS.getValue(PENDANT));
        var result = FusionData.combine(input, new ItemStack(Items.AMETHYST_SHARD), player);
        var handler = CuriosApi.getCuriosInventory(player).resolve().orElseThrow()
                .getStacksHandler("ring").orElseThrow().getStacks();
        handler.setStackInSlot(0, result);
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
        var stored = ItemStack.of(handler.getStackInSlot(0).save(new CompoundTag()));
        helper.assertTrue(player.getPersistentData().getBoolean("testEquipped")
                && FusionData.components(stored).get(0).getOrCreateTag().getInt("testTicks") == 2,
                "Original equip and tick callbacks must run with persistent state in the other physical slot");
        handler.setStackInSlot(0, ItemStack.EMPTY);
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(player));
        helper.assertTrue(!player.getPersistentData().getBoolean("testEquipped"), "Unequip must reach the original");
        helper.succeed();
    }
}
