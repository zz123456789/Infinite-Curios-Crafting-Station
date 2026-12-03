package dev.infinitecurios.station;

import dev.infinitecurios.InfiniteCurios;
import dev.infinitecurios.fusion.FusionData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class StationMenu extends ItemCombinerMenu {
    // Remove the title band from the vanilla smithing layout on both sides of the connection.
    static final int HEADER_TRIM = 34;
    static final int WORK_ROW_Y = 47 - HEADER_TRIM;
    private final DataSlot syncLimitReached = DataSlot.standalone();

    public StationMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public StationMenu(int id, Inventory inventory, FriendlyByteBuf ignored) {
        this(id, inventory);
    }

    public StationMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(InfiniteCurios.STATION_MENU.get(), id, inventory, access);
        addDataSlot(syncLimitReached);
    }

    @Override
    protected ItemCombinerMenuSlotDefinition createInputSlotDefinitions() {
        return ItemCombinerMenuSlotDefinition.create()
                .withSlot(0, 27, WORK_ROW_Y, this::canMoveIntoInputSlots)
                .withSlot(1, 76, WORK_ROW_Y, this::canMoveIntoInputSlots)
                .withResultSlot(2, 134, WORK_ROW_Y)
                .build();
    }

    @Override
    protected Slot addSlot(Slot slot) {
        // ItemCombinerMenu creates the inventory and hotbar at fixed vanilla coordinates.
        if (slot.container instanceof Inventory) {
            slot = new Slot(slot.container, slot.getContainerSlot(), slot.x, slot.y - HEADER_TRIM);
        }
        return super.addSlot(slot);
    }

    @Override
    protected boolean canMoveIntoInputSlots(ItemStack stack) {
        return FusionData.isIngredient(stack, player);
    }

    @Override
    public void createResult() {
        if (!player.level().isClientSide) {
            ItemStack result = FusionData.combine(inputSlots.getItem(0), inputSlots.getItem(1), player);
            boolean blocked = !result.isEmpty() && !FusionData.canSyncWithIdentity(result);
            syncLimitReached.set(blocked ? 1 : 0);
            resultSlots.setItem(0, blocked ? ItemStack.EMPTY : result);
        }
    }

    boolean isSyncLimitReached() {
        return syncLimitReached.get() != 0;
    }

    @Override
    protected boolean mayPickup(Player player, boolean hasResult) {
        return hasResult && stillValid(player)
                && !inputSlots.getItem(0).isEmpty() && !inputSlots.getItem(1).isEmpty();
    }

    @Override
    protected void onTake(Player player, ItemStack result) {
        // Update both inputs before rebuilding the preview for the next pair.
        inputSlots.getItem(0).shrink(1);
        inputSlots.getItem(1).shrink(1);
        inputSlots.setChanged();
        access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE,
                SoundSource.BLOCKS, 0.8F, 1.2F));
    }

    @Override
    protected boolean isValidBlock(BlockState state) {
        return state.is(InfiniteCurios.STATION.get());
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != resultSlots && super.canTakeItemForPickAll(stack, slot);
    }
}
