package cam72cam.mod.item;

import cam72cam.mod.resource.TransferContext;
import cam72cam.mod.serialization.SerializationException;
import cam72cam.mod.serialization.TagCompound;
import cam72cam.mod.serialization.TagField;
import cam72cam.mod.serialization.TagMapped;
import cam72cam.mod.util.RegistryUtil;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import cam72cam.mod.serialization.*;
import org.jetbrains.annotations.ApiStatus;

import javax.annotation.Nonnull;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;

/** Standard IInventory implementation */
@TagMapped(ItemStackHandler.TagMapper.class)
public class ItemStackHandler implements IInventory {
    public final net.neoforged.neoforge.items.ItemStackHandler internal;
    protected BiPredicate<Integer, ItemStack> checkSlot = (integer, itemStack) -> true;
    private final List<Consumer<Integer>> onChanged = new ArrayList<>();
    private Function<Integer, Integer> slotLimit = null;


    public ItemStackHandler(int size) {
        this.internal = new ItemStackHandlerWrapper(size);
    }

    public ItemStackHandler() {
        this(1);
    }

    /** Get notified any time a stack changes (which slot) */
    public void onChanged(Consumer<Integer> fn) {
        onChanged.add(fn);
    }

    /** Set slot limiter */
    public void setSlotLimit(Function<Integer, Integer> limiter) {
        slotLimit = limiter;
    }

    /** Change the size of the inventory and return items that don't fit anymore */
    public List<ItemStack> setSize(int inventorySize) {
        if (inventorySize == getSlotCount()) {
            return Collections.emptyList();
        }

        List<ItemStack> keep = new ArrayList<>();
        List<ItemStack> extra = new ArrayList<>();
        if (internal.getSlots() > inventorySize) {
            for (int i = 0; i < internal.getSlots(); i++) {
                (i < inventorySize ? keep : extra).add(get(i));
            }
        }
        internal.setSize(inventorySize);
        for (int i = 0; i < keep.size(); i++) {
            internal.setStackInSlot(i, keep.get(i).internal());
        }
        return extra;
    }

    @Override
    public int getSlotCount() {
        return internal.getSlots();
    }

    @Override
    public ItemStack get(int slot) {
        return new ItemStack(internal.getStackInSlot(slot));
    }

    @Override
    public void set(int slot, ItemStack stack) {
        internal.setStackInSlot(slot, stack.internal());
    }

    /** Don't call this method unless you know what you're doing! */
    @ApiStatus.AvailableSince("1.3.2")
    public void setUnchecked(int slot, ItemStack stack) {
        ((ItemStackHandlerWrapper)internal).setStackInSlotUnchecked(slot, stack.internal());
    }

    @Override
    public ItemStack insert(int slot, ItemStack source, TransferContext context) {
        return new ItemStack(internal.insertItem(slot, source.internal(), context.simulate));
    }

    /** Don't call this method unless you know what you're doing! */
    @ApiStatus.AvailableSince("1.3.2")
    public ItemStack insertUnchecked(int slot, ItemStack stack, TransferContext context) {
        return new ItemStack(((ItemStackHandlerWrapper)internal).insertItemUnchecked(slot, stack.internal(), context.simulate));
    }

    @Override
    public ItemStack extract(int slot, int amount, TransferContext context) {
        return new ItemStack(internal.extractItem(slot, amount, context.simulate));
    }

    @Override
    public int getLimit(int slot) {
        return internal.getSlotLimit(slot);
    }

    @Deprecated
    public TagCompound save() {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, RegistryUtil.getRegistry());
        internal.serialize(output);
        return new TagCompound(output.buildResult());
    }

    @Deprecated
    public void load(TagCompound items) {
        ValueInput input = TagValueInput.create(ProblemReporter.DISCARDING, RegistryUtil.getRegistry(), items.internal);
        internal.deserialize(input);
    }

    class ItemStackHandlerWrapper extends net.neoforged.neoforge.items.ItemStackHandler {
        public ItemStackHandlerWrapper(int size) {
            super(size);
        }

        @Override
        public void setStackInSlot(int slot, @Nonnull net.minecraft.world.item.ItemStack stack) {
            if (checkSlot.test(slot, new ItemStack(stack))) {
                super.setStackInSlot(slot, stack);
            }
        }

        @Override
        @Nonnull
        public net.minecraft.world.item.ItemStack insertItem(int slot, @Nonnull net.minecraft.world.item.ItemStack stack, boolean simulate) {
            return checkSlot.test(slot, new ItemStack(stack)) ? super.insertItem(slot, stack.copy(), simulate) : stack;
        }

        public void setStackInSlotUnchecked(int slot, @Nonnull net.minecraft.world.item.ItemStack stack) {
            super.setStackInSlot(slot, stack);
        }

        public net.minecraft.world.item.ItemStack insertItemUnchecked(int slot, @Nonnull net.minecraft.world.item.ItemStack stack, boolean simulate) {
            return super.insertItem(slot, stack.copy(), simulate);
        }

        @Override
        public boolean isItemValid(int slot, @Nonnull net.minecraft.world.item.ItemStack stack) {
            return checkSlot.test(slot, new ItemStack(stack));
        }

        @Override
        public int getSlotLimit(int slot) {
            return slotLimit == null ? super.getSlotLimit(slot) : Math.min(super.getSlotLimit(slot), slotLimit.apply(slot));
        }

        @Override
        protected void onContentsChanged(int slot) {
            super.onContentsChanged(slot);
            onChanged.forEach(f -> f.accept(slot));
        }
    }

    public static class TagMapper implements cam72cam.mod.serialization.TagMapper<ItemStackHandler> {
        @Override
        public TagAccessor<ItemStackHandler> apply(Class<ItemStackHandler> type, String fieldName, TagField tag) throws SerializationException {
            Constructor<ItemStackHandler> ctr;
            try {
                ctr = type.getDeclaredConstructor();
                ctr.setAccessible(true);
            } catch (NoSuchMethodException e) {
                throw new SerializationException("Unable to detect constructor for " + type, e);
            }
            return new TagAccessor<>(
                    (d, o) -> {
                        if (o == null) {
                            d.remove(fieldName);
                            return;
                        }
                        d.set(fieldName, o.save());
                    },
                    (d, w) -> {
                        try {
                            ItemStackHandler o = ctr.newInstance();
                            o.load(d.get(fieldName));
                            return o;
                        } catch (InstantiationException | IllegalAccessException | InvocationTargetException e) {
                            throw new SerializationException("Unable to construct item stack handler " + type, e);
                        }
                    }
            );
        }
    }
}
