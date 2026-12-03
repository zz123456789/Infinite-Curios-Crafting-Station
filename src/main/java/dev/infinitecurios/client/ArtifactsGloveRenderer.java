package dev.infinitecurios.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderArmEvent;

/** Binds to the two public Artifacts 9.5 rendering methods only when its arm handler is present. */
public final class ArtifactsGloveRenderer {
    private record Methods(Class<?> wearable, MethodHandle lookup, MethodHandle draw) {}
    private static final Methods METHODS = bind();

    private ArtifactsGloveRenderer() {}

    private static Methods bind() {
        try {
            var loader = ArtifactsGloveRenderer.class.getClassLoader();
            Class<?> renderer = Class.forName("artifacts.client.item.renderer.GloveArtifactRenderer", false, loader);
            Class<?> wearable = Class.forName("artifacts.item.wearable.WearableArtifactItem", false, loader);
            var access = MethodHandles.publicLookup();
            var getter = access.findStatic(renderer, "getGloveRenderer", MethodType.methodType(renderer, ItemStack.class))
                    .asType(MethodType.methodType(Object.class, ItemStack.class));
            var signature = MethodType.methodType(void.class, PoseStack.class, MultiBufferSource.class, int.class,
                    AbstractClientPlayer.class, HumanoidArm.class, boolean.class);
            var draw = access.findVirtual(renderer, "renderFirstPersonArm", signature)
                    .asType(signature.insertParameterTypes(0, Object.class));
            return new Methods(wearable, getter, draw);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
    }

    public static void render(ItemStack part, RenderArmEvent event) {
        if (METHODS == null || !METHODS.wearable().isInstance(part.getItem())) return;
        try {
            Object renderer = METHODS.lookup().invokeExact(part);
            if (renderer != null) {
                PoseStack pose = event.getPoseStack();
                pose.pushPose();
                try {
                    METHODS.draw().invokeExact(renderer, pose, event.getMultiBufferSource(), event.getPackedLight(),
                            event.getPlayer(), event.getArm(), part.hasFoil());
                } finally {
                    pose.popPose();
                }
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Artifacts could not render a fused glove", failure);
        }
    }
}
