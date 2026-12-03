package dev.infinitecurios.fusion.mixin;

import dev.infinitecurios.client.IronQuickCastSource;
import dev.infinitecurios.compat.iron.FusedSpellbooks;
import io.redspace.ironsspellbooks.api.util.Utils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.network.casting.QuickCastPacket", remap = false)
abstract class IronQuickCastMixin {
    @Unique private String infinitecurios$source = "";

    @Inject(method = "<init>(I)V", at = @At("RETURN"))
    private void infinitecurios$capture(int slot, CallbackInfo ci) {
        if (FMLEnvironment.dist.isClient()) infinitecurios$source = IronQuickCastSource.forIndex(slot);
    }

    @Inject(method = "toBytes", at = @At("RETURN"))
    private void infinitecurios$encode(FriendlyByteBuf buf, CallbackInfo ci) {
        if (!infinitecurios$source.isEmpty()) buf.writeUtf(infinitecurios$source);
    }

    @Inject(method = "<init>(Lnet/minecraft/network/FriendlyByteBuf;)V", at = @At("RETURN"))
    private void infinitecurios$decode(FriendlyByteBuf buf, CallbackInfo ci) {
        if (buf.isReadable()) infinitecurios$source = buf.readUtf();
    }

    @Redirect(method = "lambda$handle$0", at = @At(value = "INVOKE",
            target = "Lio/redspace/ironsspellbooks/api/util/Utils;serverSideInitiateQuickCast(Lnet/minecraft/server/level/ServerPlayer;I)Z"))
    private boolean infinitecurios$castIfCurrent(ServerPlayer player, int globalIndex) {
        return player != null && infinitecurios$source.equals(FusedSpellbooks.quickCastKey(player, globalIndex))
                && Utils.serverSideInitiateQuickCast(player, globalIndex);
    }
}
