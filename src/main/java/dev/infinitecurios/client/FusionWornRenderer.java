package dev.infinitecurios.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.ComponentSlots;
import dev.infinitecurios.fusion.FusionData;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

public final class FusionWornRenderer implements ICurioRenderer {
    public static void register() {
        CuriosRendererRegistry.register(InfiniteCurios.FUSED_CURIO.get(), FusionWornRenderer::new);
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(
            ItemStack stack, SlotContext physical, PoseStack pose, RenderLayerParent<T, M> parent,
            MultiBufferSource buffers, int light, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        // Curios displays cosmetic slots even when the underlying functional slot is hidden.
        if (!physical.visible() && !physical.cosmetic()) return;
        for (ItemStack part : FusionData.components(stack)) {
            CuriosRendererRegistry.getRenderer(part.getItem()).ifPresent(renderer -> {
                pose.pushPose();
                try {
                    renderer.render(part, ComponentSlots.context(physical, part), pose, parent, buffers, light,
                            limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch);
                } finally {
                    pose.popPose();
                }
            });
        }
    }
}
