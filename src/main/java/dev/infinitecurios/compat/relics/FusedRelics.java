package dev.infinitecurios.compat.relics;

import dev.infinitecurios.fusion.FusionData;
import it.hurts.sskirillss.relics.items.relics.base.IRelicItem;
import it.hurts.sskirillss.relics.items.relics.base.data.cast.misc.CastType;
import it.hurts.sskirillss.relics.items.relics.base.data.cast.misc.RelicContainer;
import it.hurts.sskirillss.relics.system.casts.abilities.AbilityReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;

public final class FusedRelics {
    private FusedRelics() {}

    public static List<ItemStack> addEquipped(LivingEntity wearer, List<ItemStack> original) {
        List<ItemStack> extra = new ArrayList<>();
        visitFusions(wearer, (slot, index, fusion) -> {
            for (ItemStack component : FusionData.components(fusion)) {
                if (component.getItem() instanceof IRelicItem) extra.add(component);
            }
        });
        return append(original, extra);
    }

    public static List<AbilityReference> addAbilities(LivingEntity wearer, List<AbilityReference> original) {
        if (!(wearer instanceof Player player)) return original;
        List<AbilityReference> extra = new ArrayList<>();
        visitFusions(wearer, (slot, index, fusion) -> FusionData.identity(fusion, !player.level().isClientSide)
                .ifPresent(identity -> FusionData.forEachComponent(fusion, (ordinal, part) -> {
                    if (!(part.getItem() instanceof IRelicItem relic)) return;
                    var data = relic.getRelicData().getAbilities().getAbilities();
                    for (var ability : data.values()) {
                        var id = ability.getId();
                        var cast = ability.getCastData();
                        if (cast.getType() == CastType.NONE || !cast.getContainer().contains(RelicContainer.CURIOS)
                                || !relic.canUseAbility(part, id) || !relic.canSeeAbility(player, part, id)) continue;
                        var location = new FusedRelicSlot(slot, index, identity, ordinal, BuiltInRegistries.ITEM.getKey(part.getItem()));
                        extra.add(new AbilityReference(id, location));
                    }
                })));
        return append(original, extra);
    }

    private static <T> List<T> append(List<T> original, List<T> extra) {
        if (extra.isEmpty()) return original;
        var result = new ArrayList<>(original);
        result.addAll(extra);
        return result;
    }

    private static void visitFusions(LivingEntity wearer, FusionVisitor visit) {
        CuriosApi.getCuriosInventory(wearer).ifPresent(inventory -> inventory.getCurios().forEach((slot, group) -> {
            var holder = group.getStacks();
            for (int index = 0; index < holder.getSlots(); index++) {
                var stack = holder.getStackInSlot(index);
                if (FusionData.isFused(stack)) visit.accept(slot, index, stack);
            }
        }));
    }

    @FunctionalInterface
    private interface FusionVisitor { void accept(String slot, int index, ItemStack fusion); }
}
