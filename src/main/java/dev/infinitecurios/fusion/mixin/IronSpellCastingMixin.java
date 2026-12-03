package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.compat.iron.FusedSpellbooks;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.api.util.Utils", remap = false)
abstract class IronSpellCastingMixin {
    @Inject(method = "serverSideInitiateCast", at = @At("HEAD"), cancellable = true)
    private static void infinitecurios$validateSource(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        var request = MagicData.getPlayerMagicData(player).getSyncedData().getSpellSelection();
        if (request == null || request.equipmentSlot == null || !request.equipmentSlot.startsWith(FusedSpellbooks.PREFIX)) return;
        // ISS normally falls back to the first available choice after a slot changes.
        // A delayed fused-book cast must still match the exact source and local spell index.
        String key = request.equipmentSlot;
        int index = request.index;
        var current = new SpellSelectionManager(player).getSelection();
        if (current == null || !key.equals(current.slot) || index != current.slotIndex) {
            cir.setReturnValue(false);
        }
    }
}
