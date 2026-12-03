package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.compat.relics.FusedRelics;
import it.hurts.sskirillss.relics.system.casts.abilities.AbilityReference;
import java.util.List;
import java.util.function.Function;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "it.hurts.sskirillss.relics.items.relics.base.data.cast.misc.RelicContainer$1", remap = false)
abstract class RelicsContainerMixin {
    @Inject(method = "gatherRelics()Ljava/util/function/Function;", at = @At("RETURN"), cancellable = true, require = 0)
    private void infinitecurios$relics(CallbackInfoReturnable<Function<LivingEntity, List<ItemStack>>> callback) {
        var original = callback.getReturnValue();
        callback.setReturnValue(wearer -> FusedRelics.addEquipped(wearer, original.apply(wearer)));
    }

    @Inject(method = "gatherAbilities()Ljava/util/function/Function;", at = @At("RETURN"), cancellable = true, require = 0)
    private void infinitecurios$abilities(CallbackInfoReturnable<Function<LivingEntity, List<AbilityReference>>> callback) {
        var original = callback.getReturnValue();
        callback.setReturnValue(wearer -> FusedRelics.addAbilities(wearer, original.apply(wearer)));
    }
}
