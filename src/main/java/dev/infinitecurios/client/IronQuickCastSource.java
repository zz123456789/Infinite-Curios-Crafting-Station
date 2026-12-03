package dev.infinitecurios.client;

import dev.infinitecurios.compat.iron.FusedSpellbooks;
import net.minecraft.client.Minecraft;

public final class IronQuickCastSource {
    private IronQuickCastSource() {}

    public static String forIndex(int globalIndex) {
        return FusedSpellbooks.quickCastKey(Minecraft.getInstance().player, globalIndex);
    }
}
