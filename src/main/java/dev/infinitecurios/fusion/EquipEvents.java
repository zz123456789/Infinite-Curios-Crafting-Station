package dev.infinitecurios.fusion;

import java.util.Map;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioEquipEvent;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

/** Some integrations declare a wearable solely by returning ALLOW from CurioEquipEvent. */
public final class EquipEvents {
    private static final ThreadLocal<Boolean> POSTING = new ThreadLocal<>();

    private EquipEvents() {}

    public static Event.Result decision(SlotContext slot, ItemStack stack) {
        // Slot tooltips can lack a wearer. A real listener can itself query Curios while deciding.
        if (slot.entity() == null || slot.index() < 0 || POSTING.get() != null) return Event.Result.DEFAULT;
        POSTING.set(true);
        try {
            var event = new CurioEquipEvent(stack, slot);
            MinecraftForge.EVENT_BUS.post(event);
            return event.getResult();
        } finally {
            POSTING.remove();
        }
    }

    public static Optional<SlotContext> firstAllowed(ItemStack stack, @Nullable LivingEntity wearer, @Nullable String onlySlot) {
        if (wearer == null || POSTING.get() != null) return Optional.empty();
        var inventory = CuriosApi.getCuriosInventory(wearer).resolve();
        if (inventory.isEmpty()) return Optional.empty();
        Map<String, ICurioStacksHandler> slots = inventory.get().getCurios();
        var ids = onlySlot == null ? slots.keySet().stream().sorted().toList() : List.of(onlySlot);
        for (String id : ids) {
            var handler = slots.get(id);
            if (handler == null) continue;
            var renders = handler.getRenders();
            for (int i = 0; i < handler.getStacks().getSlots(); i++) {
                var slot = new SlotContext(id, wearer, i, false, i < renders.size() && renders.get(i));
                if (decision(slot, stack) == Event.Result.ALLOW) return Optional.of(slot);
            }
        }
        return Optional.empty();
    }
}
