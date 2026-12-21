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
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import cam72cam.mod.resource.TransferContext;
import cam72cam.mod.serialization.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

@TagMapped(FluidTank.Mapper.class)
public class FluidTank implements ITank {
    // TODO clean up capacity crap.  Probably just want to implement my own fluid handler from scratch TBH
    public final net.neoforged.neoforge.fluids.capability.templates.FluidTank internal;

    private Supplier<List<Fluid>> filter;
    private final Set<Runnable> onChange = new HashSet<>();

    private FluidTank() {
        // Serialization
        this(null, 0);
    }

    public FluidTank(FluidStack fluidStack, int capacity) {
        internal = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(capacity) {
            public void onContentsChanged() {
                FluidTank.this.onChange();
            }
        };
        if (fluidStack != null) {
            internal.setFluid(fluidStack.internal);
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
        return new FluidStack(internal.getFluid());
    }

    @Override
    public int getCapacity() {
        return internal.getCapacity();
    }

    public void setCapacity(int milliBuckets) {
        if (internal.getFluidAmount() > milliBuckets) {
            internal.drain(internal.getFluidAmount() - milliBuckets, FluidAction.EXECUTE);
        }
        internal.setCapacity(milliBuckets);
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
                fluid.internal.stream().anyMatch(f -> internal.isFluidValid(new net.neoforged.neoforge.fluids.FluidStack(f, 1)));
    }

    @Override
    public int fill(FluidStack fluid, TransferContext context) {
        if (!allows(fluid.getFluid())) {
            return 0;
        }
        return internal.fill(fluid.internal, context.toFluidAction());
    }

    @Override
    public FluidStack drain(FluidStack fluid, TransferContext context) {
        if (!allows(fluid.getFluid())) {
            return new FluidStack(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
        }
        return new FluidStack(internal.drain(fluid.internal, context.toFluidAction()));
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
