package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.compat.relics.FusedRelics;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "it.hurts.sskirillss.relics.utils.EntityUtils", remap = false)
abstract class RelicsEquippedMixin {
    @Inject(method = "getEquippedRelics(Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private static void infinitecurios$equipped(LivingEntity wearer, CallbackInfoReturnable<List<ItemStack>> callback) {
        if (wearer instanceof Player) callback.setReturnValue(FusedRelics.addEquipped(wearer, callback.getReturnValue()));
    }
}
