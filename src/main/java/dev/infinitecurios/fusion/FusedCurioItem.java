package dev.infinitecurios.fusion;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.ToIntBiFunction;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.eventbus.api.Event;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioUnequipEvent;
import top.theillusivec4.curios.api.type.ISlotType;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

public final class FusedCurioItem extends Item implements ICurioItem {
    private static final String SHARED = "InfiniteCuriosComponents";

    public FusedCurioItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new dev.infinitecurios.client.FusionItemExtensions());
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new FusionContents();
    }

    @Override
    public CompoundTag getShareTag(ItemStack stack) {
        CompoundTag data = stack.hasTag() ? stack.getTag().copy() : new CompoundTag();
        stack.getCapability(FusionContents.TYPE).ifPresent(contents -> data.put(SHARED, contents.share()));
        return data;
    }

    @Override
    public void readShareTag(ItemStack stack, @Nullable CompoundTag tag) {
        stack.setTag(tag); // Also keep the mirror for vanilla packets that explicitly request the full item tag.
        if (tag != null && tag.contains(SHARED, Tag.TAG_LIST)) {
            stack.getCapability(FusionContents.TYPE).ifPresent(
                    contents -> contents.load(tag.getList(SHARED, Tag.TAG_COMPOUND), true));
        }
    }

    private static void each(ItemStack stack, SlotContext physical, BiConsumer<ICurio, SlotContext> action) {
        for (ItemStack part : FusionData.components(stack)) {
            CuriosApi.getCurio(part).ifPresent(curio -> action.accept(curio, ComponentSlots.context(physical, part)));
        }
    }

    private static boolean any(ItemStack stack, SlotContext physical, BiPredicate<ICurio, SlotContext> test) {
        for (ItemStack part : FusionData.components(stack)) {
            if (CuriosApi.getCurio(part).map(curio -> test.test(curio, ComponentSlots.context(physical, part))).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    private static int sum(ItemStack stack, SlotContext physical, ToIntBiFunction<ICurio, SlotContext> amount) {
        int total = 0;
        for (ItemStack part : FusionData.components(stack)) {
            total += CuriosApi.getCurio(part).map(curio -> amount.applyAsInt(curio, ComponentSlots.context(physical, part))).orElse(0);
        }
        return total;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity owner, int index, boolean selected) {
        if (!level.isClientSide) FusionData.ensureIdentity(stack);
        for (ItemStack part : FusionData.components(stack)) part.inventoryTick(level, owner, index, selected);
    }

    @Override
    public int getEnchantmentLevel(ItemStack stack, Enchantment enchantment) {
        int level = super.getEnchantmentLevel(stack, enchantment);
        for (ItemStack part : FusionData.components(stack)) level = Math.max(level, part.getEnchantmentLevel(enchantment));
        return level;
    }

    @Override
    public Map<Enchantment, Integer> getAllEnchantments(ItemStack stack) {
        Map<Enchantment, Integer> levels = new HashMap<>(super.getAllEnchantments(stack));
        for (ItemStack part : FusionData.components(stack)) {
            part.getAllEnchantments().forEach((enchantment, level) -> levels.merge(enchantment, level, Math::max));
        }
        return levels;
    }

    @SuppressWarnings("removal")
    @Override
    public void curioTick(SlotContext ctx, ItemStack stack) {
        if (!ctx.entity().level().isClientSide) FusionData.ensureIdentity(stack);
        each(stack, ctx, (curio, slot) -> {
            curio.curioTick(slot);
            // Curios' ICurioItem adapter does not forward the legacy client animation hook.
            if (slot.entity().level().isClientSide) {
                curio.curioAnimate(slot.identifier(), slot.index(), slot.entity());
            }
        });
        if (stack.getCapability(FusionContents.TYPE).map(FusionContents::isSpent).orElse(false)) {
            stack.setCount(0);
        }
    }

    private static void change(SlotContext physical, ItemStack stack, ItemStack other, boolean equip) {
        List<ItemStack> parts = FusionData.components(stack);
        List<ItemStack> others = FusionData.isFused(other) ? FusionData.components(other) : List.of(other);
        for (int i = 0; i < parts.size(); i++) {
            ItemStack part = parts.get(i);
            ItemStack peer = i < others.size() ? others.get(i) : ItemStack.EMPTY;
            if (FusionData.isFused(other) && ItemStack.matches(part, peer)) continue;
            CuriosApi.getCurio(part).ifPresent(curio -> {
                SlotContext ctx = ComponentSlots.context(physical, part);
                if (equip) curio.onEquip(ctx, peer);
                else curio.onUnequip(ctx, peer);
            });
        }
    }

    @Override
    public void onEquip(SlotContext ctx, ItemStack prev, ItemStack stack) {
        if (!ctx.entity().level().isClientSide) FusionData.ensureIdentity(stack);
        change(ctx, stack, prev, true);
    }

    @Override
    public void onUnequip(SlotContext ctx, ItemStack next, ItemStack stack) {
        change(ctx, stack, next, false);
    }

    @Override
    public boolean canEquip(SlotContext physical, ItemStack stack) {
        List<ItemStack> parts = FusionData.components(stack);
        for (ItemStack part : parts) {
            SlotContext ctx = ComponentSlots.context(physical, part);
            Event.Result decision = EquipEvents.decision(ctx, part);
            if (decision == Event.Result.DENY) return false;
            if (decision == Event.Result.DEFAULT && (!FusionData.isDeclaredIngredient(part, ctx.entity())
                    || !CuriosApi.getCurio(part).map(curio -> curio.canEquip(ctx)).orElse(true))) return false;
        }
        return !parts.isEmpty();
    }

    @Override
    public boolean canUnequip(SlotContext physical, ItemStack stack) {
        boolean creative = physical.entity() instanceof Player player && player.isCreative();
        for (ItemStack part : FusionData.components(stack)) {
            SlotContext ctx = ComponentSlots.context(physical, part);
            CurioUnequipEvent event = new CurioUnequipEvent(part, ctx);
            MinecraftForge.EVENT_BUS.post(event);
            if (event.getResult() == Event.Result.DENY) return false;
            if (event.getResult() == Event.Result.ALLOW) continue;
            if ((!creative && EnchantmentHelper.hasBindingCurse(part))
                    || !CuriosApi.getCurio(part).map(curio -> curio.canUnequip(ctx)).orElse(true)) return false;
        }
        return true;
    }

    private static UUID childId(UUID slot, int index, UUID modifier) {
        String name = "infinitecurios/" + slot + "/" + index + "/" + modifier;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext ctx, UUID slot, ItemStack stack) {
        Multimap<Attribute, AttributeModifier> result = LinkedHashMultimap.create();
        List<ItemStack> parts = FusionData.components(stack);
        for (int i = 0; i < parts.size(); i++) {
            ItemStack part = parts.get(i);
            int index = i;
            var modifiers = CuriosApi.getAttributeModifiers(ComponentSlots.context(ctx, part), childId(slot, i, slot), part);
            modifiers.forEach((attr, mod) -> result.put(attr, new AttributeModifier(
                    childId(slot, index, mod.getId()), mod.getName(), mod.getAmount(), mod.getOperation())));
        }
        return result;
    }

    @Override public boolean canEquipFromUse(SlotContext ctx, ItemStack stack) {
        return any(stack, ctx, ICurio::canEquipFromUse);
    }

    @Override public void onEquipFromUse(SlotContext ctx, ItemStack stack) {
        each(stack, ctx, (curio, slot) -> { if (curio.canEquipFromUse(slot)) curio.onEquipFromUse(slot); });
    }

    @Override public void curioBreak(SlotContext ctx, ItemStack stack) {
        each(stack, ctx, ICurio::curioBreak);
    }

    @Override public boolean makesPiglinsNeutral(SlotContext ctx, ItemStack stack) {
        return any(stack, ctx, ICurio::makesPiglinsNeutral);
    }

    @Override public boolean canWalkOnPowderedSnow(SlotContext ctx, ItemStack stack) {
        return any(stack, ctx, ICurio::canWalkOnPowderedSnow);
    }

    @Override public boolean isEnderMask(SlotContext ctx, EnderMan mob, ItemStack stack) {
        return any(stack, ctx, (curio, slot) -> curio.isEnderMask(slot, mob));
    }

    @Override public int getFortuneLevel(SlotContext ctx, LootContext loot, ItemStack stack) {
        return sum(stack, ctx, (curio, slot) -> curio.getFortuneLevel(slot, loot));
    }

    @Override public int getLootingLevel(SlotContext ctx, DamageSource source, LivingEntity target, int base, ItemStack stack) {
        return sum(stack, ctx, (curio, slot) -> curio.getLootingLevel(slot, source, target, base));
    }

    @Override public ICurio.DropRule getDropRule(SlotContext ctx, DamageSource source, int looting, boolean recentlyHit, ItemStack stack) {
        for (ItemStack part : FusionData.components(stack)) {
            SlotContext logical = ComponentSlots.context(ctx, part);
            var rule = CuriosApi.getCurio(part).map(curio -> curio.getDropRule(
                    logical, source, looting, recentlyHit)).orElse(ICurio.DropRule.DEFAULT);
            if (rule == ICurio.DropRule.DEFAULT) {
                rule = CuriosApi.getSlot(logical.identifier(), ctx.entity().level()).map(ISlotType::getDropRule)
                        .orElse(ICurio.DropRule.DEFAULT);
            }
            if (rule != ICurio.DropRule.DEFAULT) return rule;
        }
        return ICurio.DropRule.DEFAULT;
    }

    @Override public boolean canSync(SlotContext ctx, ItemStack stack) {
        return any(stack, ctx, ICurio::canSync);
    }

    @Override public CompoundTag writeSyncData(SlotContext ctx, ItemStack stack) {
        CompoundTag data = new CompoundTag();
        List<ItemStack> parts = FusionData.components(stack);
        for (int i = 0; i < parts.size(); i++) {
            ItemStack part = parts.get(i);
            SlotContext slot = ComponentSlots.context(ctx, part);
            String key = Integer.toString(i);
            CuriosApi.getCurio(part).ifPresent(curio -> {
                if (curio.canSync(slot)) data.put(key, curio.writeSyncData(slot));
            });
        }
        return data;
    }

    @Override public void readSyncData(SlotContext ctx, CompoundTag data, ItemStack stack) {
        List<ItemStack> parts = FusionData.components(stack);
        for (int i = 0; i < parts.size(); i++) {
            String key = Integer.toString(i);
            ItemStack part = parts.get(i);
            if (data.contains(key, Tag.TAG_COMPOUND)) CuriosApi.getCurio(part).ifPresent(
                    curio -> curio.readSyncData(ComponentSlots.context(ctx, part), data.getCompound(key)));
        }
    }
}
