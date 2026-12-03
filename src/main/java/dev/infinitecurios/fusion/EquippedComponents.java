package dev.infinitecurios.fusion;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/** Only visits components so a native Curios hit keeps its original precedence. */
public final class EquippedComponents {
    private EquippedComponents() {}

    public static List<SlotResult> find(ICuriosItemHandler handler, Predicate<ItemStack> filter, List<String> slots, boolean first) {
        List<SlotResult> matches = new ArrayList<>();
        for (var entry : handler.getCurios().entrySet()) {
            var stacks = entry.getValue().getStacks();
            var renders = entry.getValue().getRenders();
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack physical = stacks.getStackInSlot(i);
                if (!FusionData.isFused(physical)) continue;
                var ctx = new SlotContext(entry.getKey(), handler.getWearer(), i, false, i < renders.size() && renders.get(i));
                for (ItemStack part : FusionData.components(physical)) {
                    if (!filter.test(part)) continue;
                    var logical = ComponentSlots.context(ctx, part);
                    if (slots != null && !slots.contains(logical.identifier())) continue;
                    matches.add(new SlotResult(logical, part));
                    if (first) return matches;
                }
            }
        }
        return matches;
    }
}
