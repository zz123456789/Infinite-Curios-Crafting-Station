package dev.infinitecurios.compat.iron;

import java.util.function.Supplier;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The table may edit spells on this book, but the book itself always belongs to its equipped fusion. */
public final class InscriptionBookSlot extends Slot {
    private final Supplier<ItemStack> live;
    private final boolean client;
    public final boolean multipleBooks;

    public InscriptionBookSlot(Slot original, Supplier<ItemStack> live, boolean client, boolean multipleBooks) {
        super(new SimpleContainer(1), 0, original.x, original.y);
        this.index = original.index;
        this.live = live;
        this.client = client;
        this.multipleBooks = multipleBooks;
        if (client) super.set(live.get().copy());
    }

    @Override public ItemStack getItem() { return client ? super.getItem() : live.get(); }
    @Override public boolean mayPickup(Player player) { return false; }
    @Override public boolean mayPlace(ItemStack stack) { return false; }
    @Override public ItemStack remove(int count) { return ItemStack.EMPTY; }

    @Override
    public void set(ItemStack stack) {
        // Vanilla synchronizes the server's display stack into the client menu.
        if (client) super.set(stack);
    }
}
