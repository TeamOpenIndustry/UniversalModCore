package cam72cam.mod.item;

import cam72cam.mod.serialization.SerializationException;
import cam72cam.mod.serialization.TagCompound;
import cam72cam.mod.serialization.TagField;
import cam72cam.mod.serialization.TagMapped;
import cam72cam.mod.util.RegistryUtil;
import net.minecraft.core.NonNullList;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.ApiStatus;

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
    public final ItemStackHandlerWrapper internal;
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
        if (internal.size() > inventorySize) {
            for (int i = 0; i < internal.size(); i++) {
                (i < inventorySize ? keep : extra).add(get(i));
            }
        }
        internal.resize(inventorySize);
        for (int i = 0; i < keep.size(); i++) {
            internal.setUnchecked(i, ItemResource.of(keep.get(i).internal()), keep.get(i).getCount());
        }
        return extra;
    }

    @Override
    public int getSlotCount() {
        return internal.size();
    }

    @Override
    public ItemStack get(int slot) {
        return new ItemStack(internal.getResource(slot).toStack());
    }

    @Override
    public void set(int slot, ItemStack stack) {
        internal.set(slot, ItemResource.of(stack.internal()), stack.getCount());
    }

    /** Don't call this method unless you know what you're doing! */
    @ApiStatus.AvailableSince("1.3.2")
    public void setUnchecked(int slot, ItemStack stack) {
        internal.setUnchecked(slot, ItemResource.of(stack.internal()), stack.getCount());
    }

    @Override
    public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
        ItemResource resource = internal.getResource(slot);
        int cnt = stack.getCount();
        try (Transaction tx = Transaction.open()) {
            cnt -= internal.insert(slot, ItemResource.of(stack.internal()), cnt, tx);
            if (!simulate) tx.commit();
        }
        return new ItemStack(resource.toStack(cnt));
    }

    /** Don't call this method unless you know what you're doing! */
    @ApiStatus.AvailableSince("1.3.2")
    public ItemStack insertUnchecked(int slot, ItemStack stack, boolean simulate) {
        ItemResource resource = internal.getResource(slot);
        int cnt = stack.getCount();
        try (Transaction tx = Transaction.open()) {
            cnt -= internal.insertUnchecked(slot, ItemResource.of(stack.internal()), cnt, tx);
            if (!simulate) tx.commit();
        }
        return new ItemStack(resource.toStack(cnt));
    }

    @Override
    public ItemStack extract(int slot, int amount, boolean simulate) {
        ItemResource resource = internal.getResource(slot);
        int cnt = 0;
        try (Transaction tx = Transaction.openRoot()) {
            cnt = internal.extract(resource, amount, tx);
            if (!simulate) tx.commit();
        }
        return new ItemStack(resource.toStack(cnt));
    }

    @Override
    public int getLimit(int slot) {
        return internal.getCapacity(slot, ItemStack.EMPTY_RESOURCE);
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

    class ItemStackHandlerWrapper extends ItemStacksResourceHandler {
        public ItemStackHandlerWrapper(int size) {
            super(size);
        }

        @Override
        public void set(int slot, ItemResource resource, int amount) {
            if (checkSlot.test(slot, new ItemStack(resource.toStack()))) {
                super.set(slot, resource, amount);
            }
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            return checkSlot.test(slot, new ItemStack(resource.toStack())) ? super.insert(slot, resource, amount, transaction) : 0;
        }

        public void setUnchecked(int slot, ItemResource resource, int amount) {
            super.set(slot, resource, amount);
        }

        public int insertUnchecked(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            return super.insert(slot, resource, amount, transaction);
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            return checkSlot.test(slot, new ItemStack(resource.toStack()));
        }

        @Override
        protected int getCapacity(int slot, ItemResource resource) {
            return slotLimit == null ? super.getCapacity(slot, resource) : Math.min(super.getCapacity(slot, resource), slotLimit.apply(slot));
        }

        @Override
        protected void onContentsChanged(int slot, net.minecraft.world.item.ItemStack previousContents) {
            super.onContentsChanged(slot, previousContents);
            onChanged.forEach(f -> f.accept(slot));
        }

        public void resize(int capacity) {
            super.setStacks(NonNullList.withSize(capacity, net.minecraft.world.item.ItemStack.EMPTY));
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
