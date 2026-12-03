package dev.infinitecurios.compat.iron;

import dev.infinitecurios.fusion.ComponentSlots;
import dev.infinitecurios.fusion.FusionData;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.item.SpellBook;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

/** Iron's Spells treats a key starting with "spellbook" as a spellbook cast source. */
public final class FusedSpellbooks {
    public static final String PREFIX = "spellbook/infinitecurios/";

    private FusedSpellbooks() {}

    public static void forEach(Player player, BiConsumer<String, ItemStack> visitor) {
        visit(player, book -> {
            if (ISpellContainer.isSpellContainer(book.child()) && ISpellContainer.get(book.child()).isSpellWheel()) {
                visitor.accept(book.key(), book.child());
            }
        });
    }

    private record Book(SlotContext physical, UUID fusion, int ordinal, ItemStack child) {
        String key() {
            return sourceKey(physical, fusion, ordinal, ISpellContainer.get(child));
        }

        ItemStack live() {
            var handler = CuriosApi.getCuriosInventory(physical.entity()).resolve()
                    .flatMap(inventory -> inventory.getStacksHandler(physical.identifier()));
            if (handler.isEmpty() || physical.index() >= handler.get().getStacks().getSlots()) return ItemStack.EMPTY;
            var parent = handler.get().getStacks().getStackInSlot(physical.index());
            var item = ForgeRegistries.ITEMS.getKey(child.getItem());
            if (item == null) return ItemStack.EMPTY;
            return FusionData.resolveComponent(parent, fusion, ordinal, item).orElse(ItemStack.EMPTY);
        }
    }

    private static void visit(Player player, Consumer<Book> visitor) {
        CuriosApi.getCuriosInventory(player).ifPresent(inventory ->
                inventory.getCurios().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                    var stacks = entry.getValue().getStacks();
                    for (int i = 0; i < stacks.getSlots(); i++) {
                        ItemStack fusion = stacks.getStackInSlot(i);
                        if (!FusionData.isFused(fusion)) continue;
                        var id = FusionData.identity(fusion, !player.level().isClientSide);
                        if (id.isEmpty()) continue;
                        var physical = new SlotContext(entry.getKey(), player, i, false, true);
                        FusionData.forEachComponent(fusion, (ordinal, child) -> {
                            if ((child.getItem() instanceof SpellBook || ISpellContainer.isSpellContainer(child))
                                    && "spellbook".equals(ComponentSlots.context(physical, child).identifier())) {
                                visitor.accept(new Book(physical, id.get(), ordinal, child));
                            }
                        });
                    }
                }));
    }

    /** A native book physically in the book slot keeps its normal editor unless the wheel explicitly selected a fused book. */
    public static Optional<Editor> editorBook(Player player, ItemStack physicalBook) {
        var selection = new SpellSelectionManager(player).getCurrentSelection();
        String requested = selection == null ? null : selection.equipmentSlot;
        var books = new ArrayList<Book>();
        visit(player, book -> { if (book.child().getItem() instanceof SpellBook) books.add(book); });
        if (books.isEmpty()) return Optional.empty();
        for (int i = 0; i < books.size(); i++) {
            var book = books.get(i);
            if (ISpellContainer.isSpellContainer(book.child()) && book.key().equals(requested)) {
                return Optional.of(new Editor(books, i, player.level().isClientSide));
            }
        }
        if (physicalBook != null && !FusionData.isFused(physicalBook)) return Optional.empty();
        return Optional.of(new Editor(books, 0, player.level().isClientSide));
    }

    public static final class Editor implements Supplier<ItemStack> {
        private final List<Book> books;
        private final boolean client;
        private int index;

        private Editor(List<Book> books, int index, boolean client) {
            this.books = List.copyOf(books);
            this.index = index;
            this.client = client;
        }

        public boolean hasMultiple() { return books.size() > 1; }

        public void next() {
            for (int i = 0; i < books.size(); i++) {
                index = (index + 1) % books.size();
                if (!books.get(index).live().isEmpty()) return;
            }
        }

        @Override
        public ItemStack get() {
            ItemStack stack = books.get(index).live();
            if (!client && stack.getItem() instanceof SpellBook book && !ISpellContainer.isSpellContainer(stack)) {
                book.initializeSpellContainer(stack);
            }
            return stack;
        }
    }

    private static String sourceKey(SlotContext physical, UUID fusion, int ordinal, ISpellContainer spells) {
        // ISS sends a spell index. Changing the spell at that index invalidates an old selection.
        StringBuilder revision = new StringBuilder();
        for (var slot : spells.getActiveSpells()) {
            var spell = slot.spellData();
            revision.append(slot.index()).append('=').append(spell.getSpell().getSpellId())
                    .append('@').append(spell.getLevel()).append(';');
        }
        UUID version = UUID.nameUUIDFromBytes(revision.toString().getBytes(StandardCharsets.UTF_8));
        return PREFIX + physical.identifier() + '/' + physical.index() + '/' + fusion + '/' + ordinal + '/' + version;
    }

    /** Rediscover a live book on the current wearer before applying an indexed action. */
    public static Optional<ItemStack> resolve(Player player, String key) {
        if (key == null || !key.startsWith(PREFIX)) return Optional.empty();
        ItemStack[] found = {ItemStack.EMPTY};
        forEach(player, (candidate, book) -> {
            if (candidate.equals(key)) found[0] = book;
        });
        return found[0].isEmpty() ? Optional.empty() : Optional.of(found[0]);
    }

    public static String quickCastKey(Player player, int globalIndex) {
        if (player == null) return "";
        var choice = new SpellSelectionManager(player).getSpellSlot(globalIndex);
        return choice != null && choice.slot.startsWith(PREFIX) ? choice.slot + '#' + choice.slotIndex : "";
    }
}
