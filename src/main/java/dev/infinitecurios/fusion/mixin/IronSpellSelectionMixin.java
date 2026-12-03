package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.compat.iron.FusedSpellbooks;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager.SelectionOption;
import io.redspace.ironsspellbooks.gui.overlays.SpellSelection;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.api.magic.SpellSelectionManager", remap = false)
abstract class IronSpellSelectionMixin {
    @Shadow private void initItem(ItemStack stack, String slot) { throw new AssertionError(); }
    @Shadow private int selectionIndex;
    @Shadow private SpellSelection spellSelection;
    @Shadow public abstract SelectionOption getSpellSlot(int index);

    @Inject(method = "initCurioItems", at = @At("RETURN"))
    private void infinitecurios$addBooks(Player player, CallbackInfo ci) {
        FusedSpellbooks.forEach(player, (key, stack) -> initItem(stack, key));
    }

    @Inject(method = "makeSelection", at = @At("HEAD"))
    private void infinitecurios$allowReselection(int index, CallbackInfo ci) {
        if (index != selectionIndex || spellSelection == null) return;
        var choice = getSpellSlot(index);
        if (choice != null && (choice.slot.startsWith(FusedSpellbooks.PREFIX)
                || spellSelection.equipmentSlot.startsWith(FusedSpellbooks.PREFIX))
                && (!choice.slot.equals(spellSelection.equipmentSlot) || choice.slotIndex != spellSelection.index)) {
            // ISS's fallback can highlight the new book at the same wheel index without sending a selection.
            selectionIndex = -1;
        }
    }
}
