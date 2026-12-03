package dev.infinitecurios.fusion;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.Set;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.event.CurioEquipEvent;
import top.theillusivec4.curios.api.event.CurioAttributeModifierEvent;
import top.theillusivec4.curios.api.event.DropRulesEvent;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.mixin.CuriosUtilMixinHooks;

@GameTestHolder("infinitecurios")
@PrefixGameTestTemplate(false)
public final class ComponentBehaviorGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        return new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "ComponentTester"));
    }

    public static final class EventOnlyWearable {
        @SubscribeEvent
        public void equip(CurioEquipEvent event) {
            if (!event.getStack().is(Items.FEATHER)) return;
            if (event.getEntity() == null) throw new AssertionError("Equip probes need a real wearer");
            // Integrations can check the inventory from their eligibility event.
            CuriosApi.getCuriosInventory(event.getEntity()).ifPresent(inv -> inv.findFirstCurio(Items.FEATHER));
            if (event.getSlotContext().identifier().equals("head")) event.setResult(Event.Result.ALLOW);
        }

        @SubscribeEvent
        public void attributes(CurioAttributeModifierEvent event) {
            if (event.getItemStack().is(Items.FEATHER) && event.getSlotContext().identifier().equals("head")) {
                event.addModifier(Attributes.ARMOR, new AttributeModifier(event.getUuid(), "test headwear",
                        3, AttributeModifier.Operation.ADDITION));
            }
        }
    }

    @GameTest(template = "empty")
    public static void eventOnlyWearable(GameTestHelper helper) {
        var wearer = player(helper);
        var inventory = CuriosApi.getCuriosInventory(wearer).resolve().orElseThrow();
        var feather = new ItemStack(Items.FEATHER);
        var integration = new EventOnlyWearable();
        MinecraftForge.EVENT_BUS.register(integration);
        try {
            helper.assertTrue(CuriosApi.getCurio(feather).resolve().isEmpty() && !FusionData.isIngredient(feather, null)
                            && !FusionData.isIngredient(new ItemStack(Items.DIRT), wearer),
                    "Only a real wearer's equip event should identify this untagged item");
            var combined = FusionData.combine(feather, new ItemStack(Items.AMETHYST_SHARD), wearer);
            helper.assertTrue(!combined.isEmpty() && CuriosApi.getItemStackSlots(combined, wearer).keySet()
                            .containsAll(Set.of("head", "ring")),
                    "The station and wearer-aware slot union should include event-only accessories");
            helper.assertTrue(!inventory.getStacksHandler("necklace").orElseThrow().getStacks().isItemValid(0, combined),
                    "Unrelated physical slots should reject the composite");
            for (String id : Set.of("head", "ring")) {
                var slots = inventory.getStacksHandler(id).orElseThrow().getStacks();
                helper.assertTrue(slots.isItemValid(0, combined), "Cannot equip in " + id);
                slots.setStackInSlot(0, combined);
                MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(wearer));
                helper.assertTrue(inventory.findFirstCurio(Items.FEATHER).orElseThrow().slotContext().identifier().equals("head")
                                && wearer.getAttributeValue(Attributes.ARMOR) == 3,
                        "The event-only component's queries and modifier must retain its head slot");
                slots.setStackInSlot(0, ItemStack.EMPTY);
                MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(wearer));
                helper.assertTrue(wearer.getAttributeValue(Attributes.ARMOR) == 0, "Removing the fusion should clear its armor");
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(integration);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void componentReadChecks(GameTestHelper helper) {
        var wearer = player(helper);
        var inv = CuriosApi.getCuriosInventory(wearer).resolve().orElseThrow();
        var physical = inv.getEquippedCurios();
        int slots = physical.getSlots();
        ItemStack insulated = new ItemStack(Items.LEATHER_BOOTS);
        insulated.enchant(Enchantments.VANISHING_CURSE, 1);
        ItemStack composite = FusionData.combine(insulated, new ItemStack(Items.PRISMARINE_CRYSTALS), wearer);
        var necklace = inv.getStacksHandler("necklace").orElseThrow().getStacks();
        necklace.setStackInSlot(0, composite);
        helper.assertTrue(CuriosUtilMixinHooks.isFreezeImmune(wearer), "Insulation should work in a different slot");
        helper.assertTrue(EnchantmentHelper.hasVanishingCurse(composite), "The normal death check must see the source curse");
        var comparison = NbtPredicate.getEntityTagToCompare(wearer).getList("Inventory", Tag.TAG_COMPOUND);
        helper.assertTrue(comparison.stream().anyMatch(tag -> ((CompoundTag) tag).getString("id").equals("minecraft:leather_boots")),
                "The vanilla entity NBT predicate should see constituent items");
        int equipped = 0;
        for (int i = 0; i < physical.getSlots(); i++) {
            if (!physical.getStackInSlot(i).isEmpty()) equipped++;
        }
        helper.assertTrue(equipped == 1 && slots == physical.getSlots(), "Read support must not introduce writable inventory slots");
        var death = new DropRulesEvent(wearer, inv, wearer.damageSources().generic(), 0, false);
        death.addOverride(stack -> stack.is(Items.LEATHER_BOOTS), ICurio.DropRule.ALWAYS_KEEP);
        MinecraftForge.EVENT_BUS.post(death);
        helper.assertTrue(death.getOverrides().get(0).getA().test(composite), "An original item death override should match its composite");
        necklace.setStackInSlot(0, ItemStack.EMPTY);
        helper.assertTrue(!CuriosUtilMixinHooks.isFreezeImmune(wearer), "Insulation should end immediately on removal");
        helper.succeed();
    }

    public static final class ChangeCounter {
        private final FakePlayer wearer;
        int rings;
        int necklaces;

        ChangeCounter(FakePlayer wearer) {
            this.wearer = wearer;
        }

        @SubscribeEvent
        public void change(CurioChangeEvent event) {
            if (event.getEntity() != wearer) return;
            if (event.getTo().is(Items.AMETHYST_SHARD) && event.getIdentifier().equals("ring")) rings++;
            if (event.getTo().is(Items.PRISMARINE_CRYSTALS) && event.getIdentifier().equals("necklace")) necklaces++;
        }
    }

    @GameTest(template = "empty")
    public static void liveQueryAndChangeEvents(GameTestHelper helper) {
        var wearer = player(helper);
        var inv = CuriosApi.getCuriosInventory(wearer).resolve().orElseThrow();
        var combined = FusionData.combine(new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.PRISMARINE_CRYSTALS), wearer);
        var handler = inv.getStacksHandler("ring").orElseThrow().getStacks();
        var counter = new ChangeCounter(wearer);
        MinecraftForge.EVENT_BUS.register(counter);
        try {
            handler.setStackInSlot(0, combined);
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(wearer));
            helper.assertTrue(counter.rings == 1 && counter.necklaces == 1, "Both source changes should reach event listeners");
            var pendant = inv.findFirstCurio(Items.PRISMARINE_CRYSTALS).orElseThrow().stack();
            pendant.getOrCreateTag().putInt("charges", 17);
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(wearer));
            helper.assertTrue(counter.rings == 1 && counter.necklaces == 2, "The unchanged ring should not be reported again");
            var reloaded = ItemStack.of(combined.save(new CompoundTag()));
            helper.assertTrue(FusionData.components(reloaded).get(1).getOrCreateTag().getInt("charges") == 17,
                    "A write to a found item should survive serialization");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(counter);
        }
        helper.succeed();
    }
}
