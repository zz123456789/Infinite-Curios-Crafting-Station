package dev.infinitecurios.compat.relics;

import dev.infinitecurios.fusion.FusionData;
import it.hurts.sskirillss.relics.system.casts.slots.base.SlotReference;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;

/** Relics serializes the reference class name and reconstructs it for each cast. */
public final class FusedRelicSlot extends SlotReference {
    private String slot = "";
    private int index = -1;
    private UUID identity;
    private int ordinal = -1;
    private ResourceLocation item;

    public FusedRelicSlot() {}

    FusedRelicSlot(String slot, int index, UUID identity, int ordinal, ResourceLocation item) {
        this.slot = slot;
        this.index = index;
        this.identity = identity;
        this.ordinal = ordinal;
        this.item = item;
    }

    @Override
    public ItemStack gatherStack(Player player) {
        if (slot.isEmpty() || index < 0 || identity == null || ordinal < 0 || item == null) return ItemStack.EMPTY;
        return CuriosApi.getCuriosInventory(player).resolve()
                .flatMap(inventory -> inventory.getStacksHandler(slot))
                .map(group -> group.getStacks())
                .filter(stacks -> index < stacks.getSlots())
                .flatMap(stacks -> FusionData.resolveComponent(stacks.getStackInSlot(index), identity, ordinal, item))
                .orElse(ItemStack.EMPTY);
    }

    @Override
    public CompoundTag serializeNBT() {
        var tag = super.serializeNBT();
        tag.putString("slot", slot);
        tag.putInt("index", index);
        if (identity != null) tag.putUUID("fusion", identity);
        tag.putInt("ordinal", ordinal);
        if (item != null) tag.putString("item", item.toString());
        return tag;
    }

    @Override
    public SlotReference deserializeNBT(CompoundTag tag) {
        slot = tag.getString("slot");
        index = tag.contains("index", Tag.TAG_INT) ? tag.getInt("index") : -1;
        identity = tag.hasUUID("fusion") ? tag.getUUID("fusion") : null;
        ordinal = tag.contains("ordinal", Tag.TAG_INT) ? tag.getInt("ordinal") : -1;
        item = ResourceLocation.tryParse(tag.getString("item"));
        return this;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FusedRelicSlot ref && index == ref.index && ordinal == ref.ordinal
                && slot.equals(ref.slot) && Objects.equals(identity, ref.identity) && Objects.equals(item, ref.item);
    }

    @Override
    protected boolean canEqual(Object other) { return other instanceof FusedRelicSlot; }

    @Override
    public int hashCode() { return Objects.hash(slot, index, identity, ordinal, item); }
}
