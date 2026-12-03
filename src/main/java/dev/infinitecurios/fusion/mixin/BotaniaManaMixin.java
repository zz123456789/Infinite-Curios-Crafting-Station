package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.fusion.FusionData;
import java.util.ArrayList;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "vazkii.botania.common.impl.mana.ManaItemHandlerImpl", remap = false)
abstract class BotaniaManaMixin {
    // Botania reads this local container to discover mana providers. Only this read sees
    // the expanded list. Its capability checks and transfers run on the original stacks.
    @ModifyVariable(method = "getManaAccesories", at = @At("STORE"), ordinal = 0, require = 0)
    private Container infinitecurios$manaSources(Container worn) {
        for (int i = 0; i < worn.getContainerSize(); i++) {
            if (!FusionData.isFused(worn.getItem(i))) continue;
            var sources = new ArrayList<ItemStack>(worn.getContainerSize());
            for (int slot = 0; slot < worn.getContainerSize(); slot++) {
                ItemStack stack = worn.getItem(slot);
                if (FusionData.isFused(stack)) sources.addAll(FusionData.components(stack));
                else if (!stack.isEmpty()) sources.add(stack);
            }
            return new SimpleContainer(sources.toArray(ItemStack[]::new));
        }
        return worn;
    }
}
