package dev.infinitecurios.fusion;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.AutoRegisterCapability;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.registries.ForgeRegistries;

/** One persistent set of live component stacks per physical fusion. Query users can mutate them. */
@AutoRegisterCapability
final class FusionContents implements ICapabilitySerializable<ListTag> {
    static final Capability<FusionContents> TYPE = CapabilityManager.get(new CapabilityToken<>() {});
    private final LazyOptional<FusionContents> self = LazyOptional.of(() -> this);
    private final List<Entry> entries = new ArrayList<>();
    private long lastOversizeCheck;
    private boolean oversizedIdentity;

    boolean canAssignIdentity(ItemStack stack) {
        // A near-limit 1.0 stack can still be worn safely. Retry periodically if its contents shrink.
        long now = System.nanoTime();
        if (oversizedIdentity && now - lastOversizeCheck < 30_000_000_000L) return false;
        oversizedIdentity = !FusionData.canSyncWithIdentity(stack);
        lastOversizeCheck = now;
        return !oversizedIdentity;
    }

    // Keep missing registry entries through saves so reinstalling a source mod restores its items.
    private static final String ORDINAL = "InfiniteCuriosOrdinal";
    private record Entry(ItemStack stack, @Nullable CompoundTag missing, int ordinal) {}

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> type, @Nullable Direction face) {
        return TYPE.orEmpty(type, self);
    }

    List<ItemStack> active() {
        return entries.stream().map(Entry::stack).filter(stack -> !stack.isEmpty()).toList();
    }

    boolean isComplete() {
        return entries.stream().noneMatch(entry -> entry.missing() != null) && !isSpent();
    }

    boolean isSpent() {
        return entries.stream().allMatch(entry -> entry.missing() == null && entry.stack().isEmpty());
    }

    void addCopy(ItemStack component) {
        entries.add(new Entry(component.copyWithCount(1), null, entries.size()));
    }

    void forEachComponent(BiConsumer<Integer, ItemStack> visitor) {
        for (Entry entry : entries) {
            if (!entry.stack().isEmpty()) visitor.accept(entry.ordinal(), entry.stack());
        }
    }

    Optional<ItemStack> resolve(int ordinal, ResourceLocation expectedItem) {
        for (Entry entry : entries) {
            if (entry.ordinal() == ordinal && !entry.stack().isEmpty()
                    && expectedItem.equals(ForgeRegistries.ITEMS.getKey(entry.stack().getItem()))) {
                return Optional.of(entry.stack());
            }
        }
        return Optional.empty();
    }

    private static void append(ListTag list, CompoundTag tag, int ordinal) {
        // Implicit ordinals cost no bytes. A consumed or unavailable earlier leaf must
        // never renumber a surviving one, including in the client projection.
        if (ordinal != list.size()) tag.putInt(ORDINAL, ordinal);
        else tag.remove(ORDINAL);
        list.add(tag);
    }

    @Override
    public ListTag serializeNBT() {
        ListTag result = new ListTag();
        for (Entry entry : entries) {
            if (entry.missing() != null) {
                append(result, entry.missing().copy(), entry.ordinal());
            } else if (!entry.stack().isEmpty()) {
                append(result, entry.stack().save(new CompoundTag()), entry.ordinal());
            }
        }
        return result;
    }

    @Override
    public void deserializeNBT(ListTag data) {
        load(data, false);
    }

    ListTag share() {
        ListTag result = new ListTag();
        for (Entry component : entries) {
            ItemStack stack = component.stack();
            if (stack.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putString("id", ForgeRegistries.ITEMS.getKey(stack.getItem()).toString());
            CompoundTag shared = stack.getShareTag();
            if (shared != null) entry.put("tag", shared.copy());
            append(result, entry, component.ordinal());
        }
        return result;
    }

    void load(ListTag data, boolean shared) {
        entries.clear();
        int previousOrdinal = -1;
        for (int i = 0; i < data.size(); i++) {
            CompoundTag entry = data.getCompound(i);
            int ordinal = entry.contains(ORDINAL, net.minecraft.nbt.Tag.TAG_INT) ? entry.getInt(ORDINAL) : i;
            if (ordinal <= previousOrdinal || ordinal > Integer.MAX_VALUE - (data.size() - i)) {
                ordinal = previousOrdinal + 1;
            }
            previousOrdinal = ordinal;
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("id"));
            if (id == null || !ForgeRegistries.ITEMS.containsKey(id)) {
                entries.add(new Entry(ItemStack.EMPTY, entry.copy(), ordinal));
                continue;
            }
            Item item = ForgeRegistries.ITEMS.getValue(id);
            // Valid composites always contain leaves. Never recursively instantiate a malformed payload.
            if (item == null || item instanceof FusedCurioItem) continue;
            ItemStack stack;
            if (shared) {
                stack = new ItemStack(item);
                stack.readShareTag(entry.contains("tag") ? entry.getCompound("tag").copy() : null);
            } else {
                stack = ItemStack.of(entry.copy());
            }
            if (!stack.isEmpty()) entries.add(new Entry(stack, null, ordinal));
        }
    }
}
