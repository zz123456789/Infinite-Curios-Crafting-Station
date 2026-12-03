package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.client.ArtifactsGloveRenderer;
import dev.infinitecurios.fusion.VisibleHandComponents;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.client.event.RenderArmEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

@Pseudo
@Mixin(targets = "artifacts.forge.client.ArmRenderHandler", remap = false)
abstract class ArtifactsArmRenderMixin {
    // This callback runs only after Artifacts accepts its own glove setting and the event cancellation state.
    @Inject(method = "lambda$onRenderArm$0(Lnet/minecraft/world/InteractionHand;Lnet/minecraftforge/client/event/RenderArmEvent;Ltop/theillusivec4/curios/api/type/capability/ICuriosItemHandler;)V",
            at = @At("TAIL"), require = 0)
    private static void infinitecurios$renderGloves(InteractionHand hand, RenderArmEvent event,
                                                    ICuriosItemHandler handler, CallbackInfo callback) {
        handler.getCurios().values().forEach(slots -> VisibleHandComponents.in(slots, hand)
                .forEachOrdered(part -> ArtifactsGloveRenderer.render(part, event)));
    }
}
