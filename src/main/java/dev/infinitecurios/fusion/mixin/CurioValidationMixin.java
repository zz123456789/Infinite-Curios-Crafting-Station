package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.FusionData;
import dev.infinitecurios.fusion.EquipEvents;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.ISlotType;

@Mixin(targets = "top.theillusivec4.curios.mixin.CuriosImplMixinHooks", remap = false)
abstract class CurioValidationMixin {
    @Inject(method = "testCurioPredicates", at = @At("HEAD"), cancellable = true)
    private static void infinitecurios$testComponents(Set<ResourceLocation> predicates, SlotResult result,
                                                      CallbackInfoReturnable<Boolean> callback) {
        if (FusionData.isFused(result.stack())) {
            callback.setReturnValue(FusionData.components(result.stack()).stream().anyMatch(component ->
                    CuriosApi.testCurioPredicates(predicates, new SlotResult(result.slotContext(), component))));
        }
    }

    @Inject(method = "isStackValid", at = @At("HEAD"), cancellable = true)
    private static void infinitecurios$validateComponents(SlotContext slot, ItemStack stack,
                                                          CallbackInfoReturnable<Boolean> callback) {
        if (FusionData.isFused(stack)) {
            var parts = FusionData.components(stack);
            boolean allowed = parts.stream().anyMatch(part -> CuriosApi.isStackValid(slot, part))
                    || parts.stream().anyMatch(part -> EquipEvents.decision(slot, part) == Event.Result.ALLOW);
            callback.setReturnValue(allowed);
        }
    }

    @Inject(method = "getItemStackSlots(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Map;",
            at = @At("RETURN"), cancellable = true)
    private static void infinitecurios$includeEventSlots(ItemStack stack, LivingEntity wearer,
                                                       CallbackInfoReturnable<Map<String, ISlotType>> callback) {
        if (!FusionData.isFused(stack) || wearer == null) return;
        var parts = FusionData.components(stack);
        Map<String, ISlotType> result = new HashMap<>(callback.getReturnValue());
        CuriosApi.getEntitySlots(wearer).forEach((id, slot) -> {
            if (!result.containsKey(id) && parts.stream().anyMatch(part -> EquipEvents.firstAllowed(part, wearer, id).isPresent())) {
                result.put(id, slot);
            }
        });
        callback.setReturnValue(result);
    }
}
