package dev.infinitecurios.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.infinitecurios.fusion.FusionData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

final class FusionItemRenderer extends BlockEntityWithoutLevelRenderer {
    FusionItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet models) {
        super(dispatcher, models);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        Minecraft minecraft = Minecraft.getInstance();
        List<ItemStack> parts = FusionData.components(stack);
        if (parts.isEmpty()) {
            parts = List.of(new ItemStack(Items.NETHER_STAR));
        }
        // ItemRenderer already applied the fused item's display transform and shifted its origin to a corner.
        pose.pushPose();
        try {
            pose.translate(0.5F, 0.5F, 0.5F);
            for (int i = 0; i < parts.size(); i++) {
                ItemStack part = parts.get(i);
                if (part.isEmpty() || FusionData.isFused(part)) {
                    continue;
                }
                float left = (float) i / parts.size() - 0.5F;
                float right = (float) (i + 1) / parts.size() - 0.5F;
                MultiBufferSource slice = type -> new SliceConsumer(() -> buffers.getBuffer(type),
                        type.mode(), type.format(), pose.last(), left, right);
                minecraft.getItemRenderer().renderStatic(minecraft.player, part, ItemDisplayContext.GUI, false,
                        new PoseStack(), slice, minecraft.level, light, overlay, 0);
            }
        } finally {
            pose.popPose();
        }
    }
}
