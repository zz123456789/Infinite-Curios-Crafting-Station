package dev.infinitecurios.fusion;

import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.loading.FMLEnvironment;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.ISlotType;

public final class ComponentSlots {
    private static final ThreadLocal<Boolean> RESOLVING = new ThreadLocal<>();

    private ComponentSlots() {}

    /** Prefer the physical slot, falling back to the source's own slot for cross-slot effects. */
    public static SlotContext context(SlotContext physical, ItemStack component) {
        // A third-party validator can itself call findFirstCurio. Avoid reentering that validator.
        if (Boolean.TRUE.equals(RESOLVING.get())) return physical;
        RESOLVING.set(true);
        try {
            Map<String, ISlotType> slots = physical.entity() == null
                    ? CuriosApi.getItemStackSlots(component, FMLEnvironment.dist.isClient())
                    : CuriosApi.getItemStackSlots(component, physical.entity());
            // Typical tagged/predicate-based curios keep the normal fast path. In particular their
            // tick, attribute and rendering calls never enumerate equip events on all player slots.
            if (physical.entity() != null && (slots.isEmpty() || !FusionData.isDeclaredIngredient(component, physical.entity()))) {
                if (EquipEvents.decision(physical, component) == Event.Result.ALLOW) return physical;
                var allowed = EquipEvents.firstAllowed(component, physical.entity(), null);
                if (allowed.isPresent()) {
                    var logical = allowed.get();
                    return new SlotContext(logical.identifier(), physical.entity(), logical.index(), physical.cosmetic(), physical.visible());
                }
            }
            if (slots.isEmpty() || slots.containsKey(physical.identifier())) return physical;
            String id = slots.keySet().stream().sorted().findFirst().orElseThrow();
            return new SlotContext(id, physical.entity(), physical.index(), physical.cosmetic(), physical.visible());
        } finally {
            RESOLVING.remove();
        }
    }
}
