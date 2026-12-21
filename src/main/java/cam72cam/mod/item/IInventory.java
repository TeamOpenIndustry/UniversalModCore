package cam72cam.mod.item;

import cam72cam.mod.resource.TransferContext;
import org.jetbrains.annotations.ApiStatus;

public interface IInventory {
    /* TODO 1.7.10
    @ApiStatus.Internal
    static IInventory from(IItemHandlerModifiable inv) {
        return new IInventory() {
            @Override
            public int getSlotCount() {
                return inv.getSlots();
            }

            @Override
            public ItemStack get(int slot) {
                return new ItemStack(inv.getStackInSlot(slot));
            }

            @Override
            public void set(int slot, ItemStack stack) {
                inv.setStackInSlot(slot, stack.internal);
            }

            @Override
            public ItemStack insert(int slot, ItemStack source, TransferContext context) {
                return new ItemStack(inv.insertItem(slot, source.internal, context.simulate));
            }

            @Override
            public ItemStack extract(int slot, int amount, TransferContext context) {
                return new ItemStack(inv.extractItem(slot, amount, context.simulate));
            }

            @Override
            public int getLimit(int slot) {
                return get(slot).getLimit();
            }

        };
    }
    */

    @ApiStatus.Internal
    static IInventory from(net.minecraft.inventory.IInventory inventory) {
        return new IInventory() {
            @Override
            public int getSlotCount() {
                return inventory.getSizeInventory();
            }

            @Override
            public ItemStack get(int slot) {
                return new ItemStack(inventory.getStackInSlot(slot));
            }

            @Override
            public void set(int slot, ItemStack stack) {
                inventory.setInventorySlotContents(slot, stack.isEmpty() ? null : stack.internal);
                inventory.markDirty();
            }

            @Override
            public ItemStack insert(int slot, ItemStack source, TransferContext context) {
                if (source.isEmpty()) {
                    return source;
                }

                net.minecraft.item.ItemStack current = inventory.getStackInSlot(slot);

                if (current == null || current.stackSize == 0) {
                    if (!inventory.isItemValidForSlot(slot, source.internal)) {
                        return source;
                    }
                    if (!context.simulate) {
                        set(slot, source);
                    }
                    return ItemStack.EMPTY;
                }

                if (!source.internal.isItemEqual(current)) {
                    return source;
                }
                if (!net.minecraft.item.ItemStack.areItemStackTagsEqual(source.internal, current)) {
                    return source;
                }

                int space = current.getMaxStackSize() - current.stackSize;
                if (space <= 0) {
                    return source;
                }

                int toMove = Math.min(space, source.getCount());
                if (!context.simulate) {
                    ItemStack copy = source.copy();
                    copy.setCount(toMove + current.stackSize);
                    set(slot, copy);
                }

                ItemStack remainder = new ItemStack(source.internal.copy());
                remainder.setCount(source.getCount() - toMove);
                return remainder;
            }

            @Override
            public ItemStack extract(int slot, int amount, TransferContext context) {
                net.minecraft.item.ItemStack backup = inventory.getStackInSlot(slot).copy();
                net.minecraft.item.ItemStack output = inventory.decrStackSize(slot, amount);
                if (context.simulate) {
                    inventory.setInventorySlotContents(slot, backup);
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
