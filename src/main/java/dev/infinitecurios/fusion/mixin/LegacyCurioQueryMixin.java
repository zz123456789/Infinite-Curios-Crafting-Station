package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.EquippedComponents;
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

@Mixin(targets = "top.theillusivec4.curios.common.CuriosHelper", remap = false)
abstract class LegacyCurioQueryMixin {
    @Inject(method = "findEquippedCurio(Ljava/util/function/Predicate;Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;",
            at = @At("RETURN"), cancellable = true)
    private void infinitecurios$legacyLookup(Predicate<ItemStack> filter, LivingEntity wearer,
            CallbackInfoReturnable<Optional<ImmutableTriple<String, Integer, ItemStack>>> result) {
        if (result.getReturnValue().isPresent()) return;
        CuriosApi.getCuriosInventory(wearer).ifPresent(inventory -> {
            var matches = EquippedComponents.find(inventory, filter, null, true);
            if (!matches.isEmpty()) {
                var hit = matches.get(0);
                var slot = hit.slotContext();
                result.setReturnValue(Optional.of(ImmutableTriple.of(slot.identifier(), slot.index(), hit.stack())));
            }
        });
    }
}
