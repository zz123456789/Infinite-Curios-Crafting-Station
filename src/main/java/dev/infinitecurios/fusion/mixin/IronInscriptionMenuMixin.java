package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.compat.iron.FusedSpellbooks;
import dev.infinitecurios.compat.iron.InscriptionBookSlot;
import dev.infinitecurios.fusion.FusionData;
import io.redspace.ironsspellbooks.api.util.Utils;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.gui.inscription_table.InscriptionTableMenu", remap = false)
abstract class IronInscriptionMenuMixin extends AbstractContainerMenu {
    @Shadow @Final @Mutable private Slot spellBookSlot;
    @Shadow private void setupResultSlot() { throw new AssertionError(); }
    @Shadow public abstract void setSelectedSpell(int index);
    @Unique private FusedSpellbooks.Editor infinitecurios$bound;

    protected IronInscriptionMenuMixin(MenuType<?> type, int id) { super(type, id); }

    @Redirect(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At(value = "INVOKE", target = "Lio/redspace/ironsspellbooks/api/util/Utils;getPlayerSpellbookStack(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack infinitecurios$bind(Player player) {
        var physical = Utils.getPlayerSpellbookStack(player);
        infinitecurios$bound = FusedSpellbooks.editorBook(player, physical).orElse(null);
        // The ISS constructor otherwise mirrors its book slot into Curios, including on close.
        if (infinitecurios$bound != null || physical != null && FusionData.isFused(physical)) return null;
        return physical;
    }

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At("RETURN"))
    private void infinitecurios$installBookSlot(int id, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
        if (infinitecurios$bound == null) return;
        spellBookSlot = new InscriptionBookSlot(spellBookSlot, infinitecurios$bound,
                inventory.player.level().isClientSide, infinitecurios$bound.hasMultiple());
        slots.set(spellBookSlot.index, spellBookSlot);
    }

    @Override
    public void clicked(int index, int button, ClickType type, Player player) {
        if (infinitecurios$bound != null) {
            if (index == spellBookSlot.index) {
                if (button == 1 && type == ClickType.PICKUP && getCarried().isEmpty() && infinitecurios$bound.hasMultiple()) {
                    infinitecurios$bound.next();
                    if (player.level().isClientSide) spellBookSlot.set(infinitecurios$bound.get().copy());
                    setSelectedSpell(-1);
                }
                return;
            }
            setupResultSlot();
        }
        super.clicked(index, button, type, player);
    }

    @Inject(method = {"quickMoveStack", "m_7648_"}, at = @At("HEAD"), cancellable = true)
    private void infinitecurios$guardTransfer(Player player, int index, CallbackInfoReturnable<ItemStack> cir) {
        if (infinitecurios$bound == null) return;
        if (index == spellBookSlot.index) cir.setReturnValue(ItemStack.EMPTY);
        else setupResultSlot();
    }
}
