package cam72cam.mod.fluid;

import cam72cam.mod.serialization.TagCompound;
import cam72cam.mod.serialization.TagField;
import cam72cam.mod.serialization.TagMapped;
import cam72cam.mod.serialization.TagMapper;
import cam72cam.mod.util.RegistryUtil;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import cam72cam.mod.resource.TransferContext;
import cam72cam.mod.serialization.*;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

@TagMapped(FluidTank.Mapper.class)
public class FluidTank implements ITank {
    // TODO clean up capacity crap.  Probably just want to implement my own fluid handler from scratch TBH
    public final FluidStacksResourceHandler internal;

    private Supplier<List<Fluid>> filter;
    private final Set<Runnable> onChange = new HashSet<>();

    private FluidTank() {
        // Serialization
        this(null, 0);
    }

    public FluidTank(FluidStack fluidStack, int capacity) {
        internal = new FluidStacksResourceHandler(1, capacity);
        if (fluidStack != null) {
            try (Transaction tx = Transaction.openRoot()) {
                internal.insert(0, FluidResource.of(fluidStack.internal), fluidStack.getAmount(), tx);
                tx.commit();
            }
        }
    }

    private void onChange() {
        onChange.forEach(Runnable::run);
    }

    /** Add onChanged handler */
    public void onChanged(Runnable onChange) {
        this.onChange.add(onChange);
    }

    @Override
    public FluidStack getContents() {
        return new FluidStack(internal.getResource(0).toStack(internal.getAmountAsInt(0)));
    }

    @Override
    public int getCapacity() {
        return internal.getCapacityAsInt(0, FluidResource.EMPTY);
    }

    public void setCapacity(int milliBuckets) {
        if (internal.getAmountAsInt(0) > milliBuckets) {
            try (Transaction tx = Transaction.openRoot()) {
                FluidResource resource = internal.getResource(0);
                internal.extract(0, resource, internal.getAmountAsInt(0) - milliBuckets, tx);
                tx.commit();
            }
        }
        internal.capacity = milliBuckets;
    }

    /**
     * null == all
     * [] == none
     */
    public void setFilter(Supplier<List<Fluid>> filter) {
        this.filter = filter;
    }

    @Override
    public boolean allows(Fluid fluid) {
        return (filter == null || filter.get() == null || filter.get().contains(fluid)) &&
                fluid.internal.stream().anyMatch(f -> internal.isValid(0, FluidResource.of(f)));
    }

    @Override
    public int fill(FluidStack fluid, TransferContext context) {
        if (!allows(fluid.getFluid())) {
            return 0;
        }
        try (Transaction tx = context.open()) {
            return internal.insert(0, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
        }
    }

    @Override
    public FluidStack drain(FluidStack fluid, TransferContext context) {
        if (!allows(fluid.getFluid())) {
            return new FluidStack(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
        }
        int cnt;
        try (Transaction tx = context.open()) {
            cnt = internal.extract(0, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
        }
        return new FluidStack(fluid.internal.copyWithAmount(cnt));
    }

    public TagCompound write(TagCompound tag) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, RegistryUtil.getRegistry());
        internal.serialize(output);
        return new TagCompound(output.buildResult());
    }

    public void read(TagCompound tag) {
        ValueInput input = TagValueInput.create(ProblemReporter.DISCARDING, RegistryUtil.getRegistry(), tag.internal);
        internal.deserialize(input);
    }

    static class Mapper implements TagMapper<FluidTank> {
        @Override
        public TagAccessor<FluidTank> apply(Class<FluidTank> type, String fieldName, TagField tag) {
            return new TagAccessor<>(
                    ((d, o) -> {
                        if (o == null) {
                            d.remove(fieldName);
                            return;
                        }
                        d.set(fieldName, o.write(new TagCompound()));
                    }),
                    d -> {
                        FluidTank ft = new FluidTank(null, 0);
                        ft.read(d.get(fieldName));
                        return ft;
                    }
            );
        }
    }
}
