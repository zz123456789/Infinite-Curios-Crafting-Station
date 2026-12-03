package dev.infinitecurios.fusion;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.event.DropRulesEvent;

@Mod.EventBusSubscriber(modid = "infinitecurios")
public final class ComponentChangeEvents {
    private ComponentChangeEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void includeComponentsInDropOverrides(DropRulesEvent event) {
        for (var override : event.getOverrides()) {
            var filter = override.getA();
            override.setA(stack -> filter.test(stack) || FusionData.components(stack).stream().anyMatch(filter));
        }
    }

    @SubscribeEvent
    public static void changed(CurioChangeEvent event) {
        List<ItemStack> before = FusionData.components(event.getFrom());
        List<ItemStack> after = FusionData.components(event.getTo());
        if (before.isEmpty() && after.isEmpty()) return;
        var ctx = new SlotContext(event.getIdentifier(), event.getEntity(), event.getSlotIndex(), false, true);
        for (int i = 0; i < Math.max(before.size(), after.size()); i++) {
            ItemStack from = i < before.size() ? before.get(i) : ItemStack.EMPTY;
            ItemStack to = i < after.size() ? after.get(i) : ItemStack.EMPTY;
            if (ItemStack.matches(from, to)) continue;
            SlotContext oldSlot = from.isEmpty() ? ctx : ComponentSlots.context(ctx, from);
            SlotContext newSlot = to.isEmpty() ? ctx : ComponentSlots.context(ctx, to);
            if (!from.isEmpty() && !to.isEmpty() && oldSlot.equals(newSlot)) {
                post(oldSlot, from, to);
            } else {
                if (!from.isEmpty()) post(oldSlot, from, ItemStack.EMPTY);
                if (!to.isEmpty()) post(newSlot, ItemStack.EMPTY, to);
            }
        }
    }

    private static void post(SlotContext ctx, ItemStack from, ItemStack to) {
        MinecraftForge.EVENT_BUS.post(new CurioChangeEvent(ctx.entity(), ctx.identifier(), ctx.index(), from, to));
    }
}
