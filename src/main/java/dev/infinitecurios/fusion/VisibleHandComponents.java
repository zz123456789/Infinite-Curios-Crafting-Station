package dev.infinitecurios.fusion;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

/** Artifacts assigns even and odd indices to the main and off hand in each slot group. */
public final class VisibleHandComponents {
    private VisibleHandComponents() {}

    public static Stream<ItemStack> in(ICurioStacksHandler slots, InteractionHand hand) {
        var equipment = slots.getStacks();
        var cosmetic = slots.getCosmeticStacks();
        var visible = slots.getRenders();
        int start = hand == InteractionHand.MAIN_HAND ? 0 : 1;
        return IntStream.iterate(start, i -> i < equipment.getSlots(), i -> i + 2)
                .mapToObj(i -> {
                    ItemStack cover = i < cosmetic.getSlots() ? cosmetic.getStackInSlot(i) : ItemStack.EMPTY;
                    if (!cover.isEmpty()) return cover;
                    return i < visible.size() && visible.get(i) ? equipment.getStackInSlot(i) : ItemStack.EMPTY;
                })
                .filter(FusionData::isFused)
                .flatMap(stack -> FusionData.components(stack).stream());
    }
}
