package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.FusionData;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "vazkii.botania.common.item.ManaBlasterItem", remap = false)
abstract class BotaniaBlasterMixin {
    // The gun's only Container call with this descriptor checks the recoil-preventing belt.
    // Matching the descriptor also selects the same vanilla method in mapped development runs.
    @ModifyArg(method = {"use", "m_7203_"}, index = 0, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/Container;(Ljava/util/function/Predicate;)Z"))
    private Predicate<ItemStack> infinitecurios$checkRecoilGear(Predicate<ItemStack> source) {
        return stack -> source.test(stack) || FusionData.isFused(stack)
                && FusionData.components(stack).stream().anyMatch(source);
    }
}
