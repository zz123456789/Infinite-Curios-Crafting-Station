package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.FusionData;
import java.util.function.BiFunction;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "com.illusivesoulworks.elytraslot.ElytraSlotCommonMod", remap = false)
abstract class ElytraSlotMixin {
    // Keep the source's provider priority, physical visibility and first-match behavior.
    // Durability is already updated by the original's Curios tick.
    @ModifyArg(method = {"canFly", "getElytraRender"}, index = 1, require = 0, at = @At(value = "INVOKE",
            target = "Lcom/illusivesoulworks/elytraslot/platform/services/IElytraPlatform;processSlots(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/BiFunction;)V"))
    private static BiFunction<ItemStack, Boolean, Boolean> infinitecurios$visitComponents(
            BiFunction<ItemStack, Boolean, Boolean> visit) {
        return (stack, visible) -> {
            if (!FusionData.isFused(stack)) return visit.apply(stack, visible);
            for (ItemStack component : FusionData.components(stack)) {
                if (visit.apply(component, visible)) return true;
            }
            return false;
        };
    }
}
