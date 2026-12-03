package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.EquippedComponents;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

@Mixin(targets = "top.theillusivec4.curios.common.capability.CurioInventoryCapability$CurioInventoryWrapper", remap = false)
abstract class CurioQueriesMixin {
    @Inject(method = "findFirstCurio(Ljava/util/function/Predicate;)Ljava/util/Optional;", at = @At("RETURN"), cancellable = true)
    private void infinitecurios$first(Predicate<ItemStack> filter, CallbackInfoReturnable<Optional<SlotResult>> callback) {
        if (callback.getReturnValue().isPresent()) return;
        List<SlotResult> found = EquippedComponents.find((ICuriosItemHandler) (Object) this, filter, null, true);
        if (!found.isEmpty()) callback.setReturnValue(Optional.of(found.get(0)));
    }

    @Inject(method = "findCurios(Ljava/util/function/Predicate;)Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void infinitecurios$all(Predicate<ItemStack> filter, CallbackInfoReturnable<List<SlotResult>> callback) {
        infinitecurios$append(callback, EquippedComponents.find((ICuriosItemHandler) (Object) this, filter, null, false));
    }

    @Inject(method = "findCurios([Ljava/lang/String;)Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void infinitecurios$bySlot(String[] names, CallbackInfoReturnable<List<SlotResult>> callback) {
        if (names.length != 0) infinitecurios$append(callback, EquippedComponents.find((ICuriosItemHandler) (Object) this, part -> true, Arrays.asList(names), false));
    }

    @Unique
    private static void infinitecurios$append(CallbackInfoReturnable<List<SlotResult>> callback, List<SlotResult> additional) {
        if (additional.isEmpty()) return;
        List<SlotResult> combined = new ArrayList<>(callback.getReturnValue());
        combined.addAll(additional);
        callback.setReturnValue(combined);
    }
}
