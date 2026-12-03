package dev.infinitecurios.compat;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class OptionalMixinPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // These two integrations participate in the source mod's packet or slot-reference
        // protocol. Keep its own protocol intact on versions with a different implementation.
        if (targetClassName.startsWith("io.redspace.ironsspellbooks.")) {
            return hasVersion("irons_spellbooks", "1.20.1-3.16.4");
        }
        if (targetClassName.startsWith("it.hurts.sskirillss.relics.")) {
            return hasVersion("relics", "0.8.0.9", "0.8.0.13");
        }
        return true;
    }

    private static boolean hasVersion(String id, String... versions) {
        var mods = LoadingModList.get();
        if (mods == null) return false;
        var file = mods.getModFileById(id);
        return file != null && file.getMods().stream().anyMatch(mod ->
                mod.getModId().equals(id) && List.of(versions).contains(mod.getVersion().toString()));
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public void preApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
}
