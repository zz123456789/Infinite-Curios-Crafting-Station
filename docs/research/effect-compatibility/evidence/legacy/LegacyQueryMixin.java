package research.icc.legacy.mixin;

import dev.infinitecurios.fusion.ComponentSlots;
import dev.infinitecurios.fusion.FusionData;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.tuple.ImmutableTriple;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

@Mixin(targets = "top.theillusivec4.curios.common.CuriosHelper", remap = false)
abstract class LegacyQueryMixin {
    @Inject(method = "findEquippedCurio(Ljava/util/function/Predicate;Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;",
            at = @At("RETURN"), cancellable = true)
    private void iccResearch$searchChildren(Predicate<ItemStack> filter, LivingEntity wearer,
            CallbackInfoReturnable<Optional<ImmutableTriple<String, Integer, ItemStack>>> result) {
        if (result.getReturnValue().isPresent()) return;
        var inventory = CuriosApi.getCuriosInventory(wearer).resolve();
        if (inventory.isEmpty()) return;
        for (var entry : inventory.get().getCurios().entrySet()) {
            var slots = entry.getValue().getStacks();
            var render = entry.getValue().getRenders();
            for (int i = 0; i < slots.getSlots(); i++) {
                ItemStack outer = slots.getStackInSlot(i);
                if (!FusionData.isFused(outer)) continue;
                var physical = new SlotContext(entry.getKey(), wearer, i, false, i < render.size() && render.get(i));
                for (var child : FusionData.components(outer)) {
                    if (!filter.test(child)) continue;
                    var context = ComponentSlots.context(physical, child);
                    result.setReturnValue(Optional.of(new ImmutableTriple<>(context.identifier(), context.index(), child)));
                    return;
                }
            }
        }
    }
}
