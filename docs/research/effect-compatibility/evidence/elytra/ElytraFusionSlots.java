package dev.infinitecurios.research.elytra;

import com.illusivesoulworks.elytraslot.ElytraSlotCommonMod;
import dev.infinitecurios.fusion.FusionData;
import java.util.function.BiFunction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.CuriosApi;

@Pseudo
@Mixin(targets = "com.illusivesoulworks.elytraslot.ElytraSlotCommonMod", remap = false)
abstract class ElytraFusionSlots {
    // The original visitor owns provider selection, visibility and early termination.
    @ModifyArg(method = {"canFly", "getElytraRender"}, index = 1, at = @At(value = "INVOKE",
            target = "Lcom/illusivesoulworks/elytraslot/platform/services/IElytraPlatform;processSlots(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/BiFunction;)V"))
    private static BiFunction<ItemStack, Boolean, Boolean> iccs$expand(
            BiFunction<ItemStack, Boolean, Boolean> visit) {
        return (stack, visible) -> {
            if (!FusionData.isFused(stack)) return visit.apply(stack, visible);
            for (ItemStack part : FusionData.components(stack)) {
                if (visit.apply(part, visible)) return true;
            }
            return false;
        };
    }

    // Keep physical items preferred by the source's separate equipped-state lookup.
    @Inject(method = "isEquipped", at = @At("RETURN"), cancellable = true)
    private static void iccs$findOriginal(LivingEntity entity, CallbackInfoReturnable<Boolean> found) {
        if (!found.getReturnValue()) {
            CuriosApi.getCuriosInventory(entity).resolve()
                    .flatMap(inventory -> inventory.findFirstCurio(ElytraSlotCommonMod.IS_ELYTRA))
                    .ifPresent(original -> found.setReturnValue(true));
        }
    }
}
