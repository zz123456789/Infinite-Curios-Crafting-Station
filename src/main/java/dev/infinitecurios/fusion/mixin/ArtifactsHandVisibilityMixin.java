package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.VisibleHandComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.CuriosApi;

@Pseudo
@Mixin(targets = "artifacts.forge.platform.ForgePlatformHelper", remap = false)
abstract class ArtifactsHandVisibilityMixin {
    @Inject(method = "isVisibleOnHand(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;Lartifacts/item/wearable/WearableArtifactItem;)Z",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void infinitecurios$visibleOnHand(LivingEntity wearer, InteractionHand hand, @Coerce Item item,
                                              CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ()) return;
        boolean visible = CuriosApi.getCuriosInventory(wearer).map(handler -> handler.getCurios().entrySet().stream()
                .anyMatch(entry -> VisibleHandComponents.in(entry.getValue(), hand).anyMatch(part -> part.is(item)
                        && (entry.getKey().equals("hands") || CuriosApi.getItemStackSlots(part, wearer).containsKey("hands")))))
                .orElse(false);
        if (visible) result.setReturnValue(true);
    }
}
