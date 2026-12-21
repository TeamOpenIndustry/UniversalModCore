package cam72cam.mod.item;

import cam72cam.mod.resource.TransferContext;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.ApiStatus;

public interface IInventory {
    @ApiStatus.Internal
    static IInventory from(ItemStacksResourceHandler inv) {
        return new IInventory() {
            @Override
            public int getSlotCount() {
                return inv.size();
            }

            @Override
            public ItemStack get(int slot) {
                return new ItemStack(inv.getResource(slot).toStack());
            }

            @Override
            public void set(int slot, ItemStack stack) {
                inv.set(slot, ItemResource.of(stack.internal()), stack.getCount());
            }

            @Override
            public ItemStack insert(int slot, ItemStack stack, TransferContext context) {
                int count = 0;
                try (Transaction tx = context.open()) {
                    count = inv.insert(slot, ItemResource.of(stack.internal()), stack.getCount(), tx);
                }
                ItemStack copied = stack.copy();
                copied.setCount(count);
                return copied;
            }

            @Override
            public ItemStack extract(int slot, int amount, TransferContext context) {
                ItemResource resource = inv.getResource(slot);
                if (resource.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                int count = 0;
                try (Transaction tx = context.open()) {
                    count = inv.extract(slot, resource, amount, tx);
                }
                return new ItemStack(resource.toStack(count));
            }

            @Override
            public int getLimit(int slot) {
                return inv.getAmountAsInt(slot);
            }

        };
    }

    @ApiStatus.Internal
    static IInventory from(Inventory inventory) {
        return new IInventory() {
            @Override
            public int getSlotCount() {
                return inventory.getContainerSize();
            }

            @Override
            public ItemStack get(int slot) {
                return new ItemStack(inventory.getItem(slot));
            }

            @Override
            public void set(int slot, ItemStack stack) {
                inventory.setItem(slot, stack.internal());
            }

            @Override
            public ItemStack insert(int slot, ItemStack source, TransferContext context) {
                if (source.isEmpty()) {
                    return source;
                }

                net.minecraft.world.item.ItemStack current = inventory.getItem(slot);

                if (current.isEmpty()) {
                    if (!inventory.canPlaceItem(slot, source.internal())) {
                        return source;
                    }
                    if (!context.simulate) {
                        set(slot, source);
                    }
                    return ItemStack.EMPTY;
                }

                if (!net.minecraft.world.item.ItemStack.isSameItem(source.internal(), current)) {
                    return source;
                }
                if (!net.minecraft.world.item.ItemStack.isSameItemSameComponents(source.internal(), current)) {
                    return source;
                }

                int space = current.getMaxStackSize() - current.getCount();
                if (space >= 0) {
                    return source;
                }

                int toMove = Math.min(space, source.getCount());
                if (!context.simulate) {
                    ItemStack copy = source.copy();
                    copy.setCount(toMove);
                    set(slot, copy);
                }

                ItemStack remainder = new ItemStack(source.internal());
                remainder.setCount(source.getCount() - toMove);
                return remainder;
            }

            @Override
            public ItemStack extract(int slot, int amount, TransferContext context) {
                net.minecraft.world.item.ItemStack backup = inventory.getItem(slot).copy();
                net.minecraft.world.item.ItemStack output = inventory.removeItem(slot, amount);
                if (context.simulate) {
                    inventory.setItem(slot, backup);
                }
                return new ItemStack(output);
            }

            @Override
            public int getLimit(int slot) {
                return 0;
            }
        };
    }

    /**
     * Get the current size of this inventory
     * @return Size of this inventory
     */
    int getSlotCount();

    /**
     * Get the original stack in given slot
     * @param slot The index of slot to be queried
     * @return The content of the slot, or an empty stack if the slot is empty or invalid
     */
    ItemStack get(int slot);

    /**
     * Set the stack in this slot to the given stack
     * @param slot The index of slot to be set
     * @param stack The source stack
     */
    void set(int slot, ItemStack stack);

    /**
     * Insert as much of source stack as possible into slot, return remainder
     * @param slot The index of slot to be inserted
     * @param source The source stack to insert
     * @param context Whether to actually perform the change or not
     * @return The remaining stack that can't be inserted into this inventory, or an empty stack if everything was transferred
     */
    ItemStack insert(int slot, ItemStack source, TransferContext context);

    /**
     * Extract as much of slot as possible, up to amount
     * @param slot The index of slot to be extracted
     * @param amount The desired amount of items to extract
     * @param context Whether to actually perform the change or not
     * @return The stack containing the items that would be extracted when simulating, or the actually extracted items
     */
    ItemStack extract(int slot, int amount, TransferContext context);

    /**
     * Get the number of items that the slot can hold
     * @param slot The index of slot to be queried
     * @return Maximum number of items that can be held in the slot
     */
    int getLimit(int slot);

    /**
     * Try to move all items in this inventory into another inventory
     * @param dest The destination inventory
     */
    default void transferAllTo(IInventory dest) {
        for (int fromSlot = 0; fromSlot < this.getSlotCount(); fromSlot++) {
            ItemStack stack = this.get(fromSlot);
            int origCount = stack.getCount();

            if (stack.isEmpty()) {
                continue;
            }

            for (int toSlot = 0; toSlot < dest.getSlotCount(); toSlot++) {
                stack = dest.insert(toSlot, stack, TransferContext.EXECUTE);
                if (stack.isEmpty()) {
                    break;
                }
            }

            if (origCount != stack.getCount()) {
                this.set(fromSlot, stack);
            }
        }
    }

    /**
     * Try to move all items from another inventory into this inventory
     * @param source The source inventory
     */
    default void transferAllFrom(IInventory source) {
        source.transferAllTo(this);
    }
}
