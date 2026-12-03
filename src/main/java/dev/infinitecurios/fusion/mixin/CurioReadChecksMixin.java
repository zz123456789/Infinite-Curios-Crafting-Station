package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.FusionData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.CuriosApi;

@Mixin(targets = "top.theillusivec4.curios.mixin.CuriosUtilMixinHooks", remap = false)
abstract class CurioReadChecksMixin {
    @Inject(method = "isFreezeImmune", at = @At("RETURN"), cancellable = true)
    private static void infinitecurios$insulation(LivingEntity wearer, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValue() && CuriosApi.getCuriosInventory(wearer)
                .map(inv -> inv.isEquipped(stack -> stack.is(ItemTags.FREEZE_IMMUNE_WEARABLES))).orElse(false)) {
            callback.setReturnValue(true);
        }
    }

    // Curios builds this temporary Inventory snapshot specifically for vanilla entity NBT predicates.
    // Actual saves and writable handlers continue to contain a single physical item per slot.
    @Inject(method = "mergeCuriosInventory", at = @At("RETURN"))
    private static void infinitecurios$predicateInventory(CompoundTag original, Entity entity,
                                                         CallbackInfoReturnable<CompoundTag> callback) {
        if (!(entity instanceof LivingEntity wearer)) return;
        var snapshot = callback.getReturnValue();
        var contents = snapshot.getList("Inventory", Tag.TAG_COMPOUND);
        CuriosApi.getCuriosInventory(wearer).ifPresent(inv -> {
            var slots = inv.getEquippedCurios();
            for (int i = 0; i < slots.getSlots(); i++) {
                for (var part : FusionData.components(slots.getStackInSlot(i))) {
                    CompoundTag saved = part.save(new CompoundTag());
                    saved.putByte("Slot", (byte) (4444 + i));
                    contents.add(saved);
                }
            }
        });
    }
}
