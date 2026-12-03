package dev.icc.research.books.mixin;

import dev.icc.research.books.FusionBookAccess;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SpellSelectionManager.class, remap = false)
abstract class SelectionMixin {
    @Shadow private void initItem(ItemStack item, String slot) { throw new AssertionError(); }

    @Inject(method = "initCurioItems", at = @At("RETURN"))
    private void icc$appendEquippedBooks(Player player, CallbackInfo ci) {
        FusionBookAccess.forEach(player, (key, book) -> initItem(book, key));
    }
}
