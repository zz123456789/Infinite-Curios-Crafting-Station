package dev.infinitecurios.fusion;

import dev.infinitecurios.InfiniteCurios;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;

public final class FusionData {
    private static final String ID = "InfiniteCuriosIdentity";
    private static final UUID SIZE_ONLY_ID = new UUID(0, 0);
    private static final ResourceLocation UNRESTRICTED = new ResourceLocation("curios", "all");

    private FusionData() {}

    public static boolean isFused(ItemStack stack) {
        return stack.getItem() instanceof FusedCurioItem;
    }

    /** Ordered live leaves. The list is read-only; each stack retains its own capabilities. */
    public static List<ItemStack> components(ItemStack stack) {
        if (!isFused(stack)) return List.of();
        return stack.getCapability(FusionContents.TYPE).map(FusionContents::active).orElse(List.of());
    }

    /** The server assigns an ID once to a real fusion; menu previews remain deterministic. */
    static void ensureIdentity(ItemStack stack) {
        var tag = stack.getTag();
        if (tag != null && tag.hasUUID(ID)) return;
        stack.getCapability(FusionContents.TYPE).ifPresent(contents -> {
            if (contents.canAssignIdentity(stack)) stack.getOrCreateTag().putUUID(ID, UUID.randomUUID());
        });
    }

    /** Measure the complete client projection after the server assigns its permanent UUID. */
    public static boolean canSyncWithIdentity(ItemStack stack) {
        var tag = stack.getShareTag();
        if (tag == null) return false;
        tag.putUUID(ID, SIZE_ONLY_ID); // FusedCurioItem returns a fresh projection; never changes the preview.
        int estimate = tag.sizeInBytes();
        if (estimate >= 0 && estimate < 16 * 1024) return true;
        var packet = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.writeNbt(tag);
            packet.readNbt();
            return true;
        } catch (RuntimeException exceedsProtocolLimits) {
            return false;
        } finally {
            packet.release();
        }
    }

    public static Optional<UUID> identity(ItemStack stack, boolean assignIfMissing) {
        if (!isFused(stack) || stack.isEmpty()) return Optional.empty();
        if (assignIfMissing) ensureIdentity(stack);
        var tag = stack.getTag();
        return tag != null && tag.hasUUID(ID) ? Optional.of(tag.getUUID(ID)) : Optional.empty();
    }

    /** Stable ordinals survive earlier leaves being consumed or temporarily unavailable. */
    public static void forEachComponent(ItemStack stack, BiConsumer<Integer, ItemStack> visitor) {
        if (isFused(stack)) stack.getCapability(FusionContents.TYPE).ifPresent(c -> c.forEachComponent(visitor));
    }

    public static Optional<ItemStack> resolveComponent(ItemStack stack, UUID id, int ordinal, ResourceLocation expectedItem) {
        if (ordinal < 0 || identity(stack, false).filter(id::equals).isEmpty()) return Optional.empty();
        return stack.getCapability(FusionContents.TYPE).resolve().flatMap(c -> c.resolve(ordinal, expectedItem));
    }

    public static boolean isIngredient(ItemStack stack, @Nullable LivingEntity wearer) {
        if (stack.isEmpty()) return false;
        if (isFused(stack)) {
            return stack.getCapability(FusionContents.TYPE).map(FusionContents::isComplete).orElse(false);
        }
        return isDeclaredIngredient(stack, wearer) || EquipEvents.firstAllowed(stack, wearer, null).isPresent();
    }

    static boolean isDeclaredIngredient(ItemStack stack, @Nullable LivingEntity wearer) {
        if (CuriosApi.getCurio(stack).isPresent() ||
                stack.getTags().anyMatch(key -> key.location().getNamespace().equals(CuriosApi.MODID))) {
            return true;
        }
        // An unrestricted cosmetic slot alone should not make every block a crafting ingredient.
        boolean client = wearer != null && wearer.level().isClientSide;
        return CuriosApi.getSlots(client).values().stream().anyMatch(slot -> {
            var ctx = new SlotContext(slot.getIdentifier(), wearer, 0, false, true);
            var result = new SlotResult(ctx, stack);
            return slot.getValidators().stream().filter(id -> !UNRESTRICTED.equals(id))
                    .anyMatch(id -> CuriosApi.getCurioPredicate(id).map(p -> p.test(result)).orElse(false));
        });
    }

    public static ItemStack combine(ItemStack left, ItemStack right, @Nullable LivingEntity wearer) {
        if (!isIngredient(left, wearer) || !isIngredient(right, wearer)) return ItemStack.EMPTY;
        ItemStack result = new ItemStack(InfiniteCurios.FUSED_CURIO.get());
        FusionContents contents = result.getCapability(FusionContents.TYPE).orElseThrow(IllegalStateException::new);
        for (ItemStack input : List.of(left, right)) {
            if (isFused(input)) components(input).forEach(contents::addCopy);
            else contents.addCopy(input);
        }
        return result;
    }
}
