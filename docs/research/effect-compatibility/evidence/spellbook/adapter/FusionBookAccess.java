package dev.icc.research.books;

import dev.infinitecurios.fusion.ComponentSlots;
import dev.infinitecurios.fusion.FusionData;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

/** Local references are rediscovered from equipped items on each operation. */
public final class FusionBookAccess {
    private FusionBookAccess() {}

    public static void forEach(Player player, BiConsumer<String, ItemStack> visit) {
        CuriosApi.getCuriosInventory(player).ifPresent(inventory ->
                inventory.getCurios().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                    var stacks = entry.getValue().getStacks();
                    for (int slot = 0; slot < stacks.getSlots(); slot++) {
                        var leaves = FusionData.components(stacks.getStackInSlot(slot));
                        for (int child = 0; child < leaves.size(); child++) {
                            ItemStack book = leaves.get(child);
                            if (!ISpellContainer.isSpellContainer(book)) continue;
                            var physical = new SlotContext(entry.getKey(), player, slot, false, true);
                            if (!"spellbook".equals(ComponentSlots.context(physical, book).identifier())) continue;
                            // ISS classifies selections with a "spellbook" prefix as CastSource.SPELLBOOK.
                            String key = "spellbook/icc/" + entry.getKey() + "/" + slot + "/" + child;
                            visit.accept(key, book);
                        }
                    }
                }));
    }

    /** The caller must revalidate its intended spell/book after an equipment change. */
    public static Optional<ItemStack> resolve(Player player, String key) {
        ItemStack[] found = {ItemStack.EMPTY};
        forEach(player, (candidate, book) -> {
            if (candidate.equals(key)) found[0] = book;
        });
        return found[0].isEmpty() ? Optional.empty() : Optional.of(found[0]);
    }
}
