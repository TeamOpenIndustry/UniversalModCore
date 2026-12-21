package cam72cam.mod.fluid;

import cam72cam.mod.ModCore;
import cam72cam.mod.item.ItemStack;
import cam72cam.mod.resource.TransferContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public interface ITank {
    /**
     * Get a Tank that represents the contents of an itemstack.  Assumes each item can only have a single tank.
     * <p>
     * onUpdate is used for receiving the resultant modified itemstack without actually modifying the input stack (simulate)
     * <p>
     * See ImmersiveRailroading's FreightTank for an example.
     */
    static ITank getTank(ItemStack inputCopy, Consumer<ItemStack> onUpdate) {
        ResourceHandler<FluidResource> handler = ItemAccess.forStack(inputCopy.internal()).getCapability(
                Capabilities.Fluid.ITEM);
        if (handler == null) {
            return null;
        }
        return new ITank() {
            @Override
            public FluidStack getContents() {
                int amount = handler.getAmountAsInt(0);
                return new FluidStack(handler.getResource(0).toStack(amount));
            }

            @Override
            public int getCapacity() {
                return handler.getCapacityAsInt(0, FluidResource.EMPTY);
            }

            @Override
            public boolean allows(Fluid fluid) {
                return fluid.internal.stream().anyMatch(f -> handler.isValid(0, FluidResource.of(f)));
            }

            @Override
            public int fill(FluidStack fluid, TransferContext context) {
                net.minecraft.world.item.ItemStack copied = inputCopy.copy().internal();
                ResourceHandler<FluidResource> temp = ItemAccess.forStack(copied).getCapability(
                        Capabilities.Fluid.ITEM);
                try (Transaction tx = TransferContext.EXECUTE.open()) {
                    temp.insert(0, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
                }
                onUpdate.accept(new ItemStack(copied));

                try (Transaction tx = context.open()) {
                    return handler.insert(0, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
                }
            }

            @Override
            public FluidStack drain(FluidStack fluid, TransferContext context) {
                net.minecraft.world.item.ItemStack copied = inputCopy.copy().internal();
                ResourceHandler<FluidResource> temp = ItemAccess.forStack(copied).getCapability(
                        Capabilities.Fluid.ITEM);
                try (Transaction tx = TransferContext.EXECUTE.open()) {
                    temp.extract(0, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
                }
                onUpdate.accept(new ItemStack(copied));

                int cnt;
                try (Transaction tx = context.open()) {
                    cnt = handler.extract(0, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
                }
                return new FluidStack(fluid.internal.copyWithAmount(cnt));
            }
        };
    }

    @ApiStatus.Internal
    static List<ITank> getTank(ResourceHandler<FluidResource> internal) {
        return IntStream.range(0, internal.size()).mapToObj(i -> new ITank() {
            @Override
            public FluidStack getContents() {
                int amount = internal.getAmountAsInt(i);
                return new FluidStack(internal.getResource(i).toStack(amount));
            }

            @Override
            public int getCapacity() {
                return internal.getCapacityAsInt(i, FluidResource.EMPTY);
            }

            @Override
            public boolean allows(Fluid fluid) {
                return fluid.internal.stream().anyMatch(f -> internal.isValid(i, FluidResource.of(f)));
            }

            @Override
            public int fill(FluidStack fluid, TransferContext context) {
                // BUG: This is a pretty fundamental problem with how forge's fluid API works.
                // IFluidHandler should really expose a list of distinct tanks
                try (Transaction tx = context.open()) {
                    return internal.insert(i, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
                }
            }

            @Override
            public FluidStack drain(FluidStack fluid, TransferContext context) {
                // BUG: This is a pretty fundamental problem with how forge's fluid API works.
                // IFluidHandler should really expose a list of distinct tanks
                int cnt;
                try (Transaction tx = context.open()) {
                    cnt = internal.extract(i, FluidResource.of(fluid.internal), fluid.getAmount(), tx);
                }
                return new FluidStack(fluid.internal.copyWithAmount(cnt));
            }
        }).collect(Collectors.toList());
    }

    /**
     * Get the current state of fluids within this tank
     *
     * @return The original fluid stack this tank is holding
     */
    FluidStack getContents();

    /**
     * Get the maximum capacity of this tank
     *
     * @return Maximum amount of fluid that can be stored in this tank
     */
    int getCapacity();

    /**
     * Determine if a fluid is acceptable to this tank
     *
     * @param fluid
     * @return {@code true} if this tank should can the fluid as content, otherwise {@code false}
     */
    boolean allows(Fluid fluid);

    /**
     * Fill this tank with the type and amount of the given stack
     *
     * @param fluid   The fluid stack denoting the type and amount of fluid to be transferred
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of fluid that can be inserted when simulating, or the actual amount of fluid that has been inserted into the tank
     */
    int fill(FluidStack fluid, TransferContext context);

    /**
     * Drain this tank with the type and amount of the given stack
     *
     * @param fluid   The fluid stack denoting the type and amount of fluid to be transferred
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of fluid that can be extracted when simulating, or the actual amount of fluid that has been extracted from the tank
     */
    FluidStack drain(FluidStack fluid, TransferContext context);

    /**
     * Drain fluid from source tank into this tank
     *
     * @param source  The source tank
     * @param max     The maximum amount of fluid that can be transferred
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of fluid that can be transferred when simulating, or the actual amount of fluid that has been transferred
     */
    default int drain(ITank source, int max, TransferContext context) {
        ITank dest = this;

        // Max transfer into dest
        int maxTransfer = dest.getCapacity() - dest.getContents().getAmount();
        if (maxTransfer == 0) {
            return 0;
        }

        // Max transferred from source
        maxTransfer = Math.min(maxTransfer, source.getContents().getAmount());
        if (maxTransfer == 0) {
            return 0;
        }

        // Limited
        maxTransfer = Math.min(maxTransfer, max);
        if (maxTransfer == 0) {
            return 0;
        }

        // Simulate filling destination
        maxTransfer = dest.fill(new FluidStack(source.getContents().getFluid(), maxTransfer), TransferContext.SIMULATE);
        if (maxTransfer == 0) {
            return maxTransfer;
        }

        // Simulate draining source
        FluidStack allowedTransfer = source.drain(new FluidStack(source.getContents().getFluid(), maxTransfer),
                                                  TransferContext.SIMULATE);

        if (allowedTransfer.getAmount() == 0) {
            // Can't transfer anything
            return 0;
        }

        if (context.simulate) {
            // We can stop here, already performed all the necessary checks (probably).
            return allowedTransfer.getAmount();
        }

        // Fill dest
        int transferred = dest.fill(allowedTransfer, TransferContext.EXECUTE);
        // Drain source
        FluidStack check = source.drain(new FluidStack(source.getContents().getFluid(), transferred),
                                        TransferContext.EXECUTE);

        // If these don't agree there's probably a bug...
        if (check.getAmount() != transferred) {
            try {
                throw new Exception("Invalid fluid transfer!");
            } catch (Exception e) {
                ModCore.catching(e);
            }
        }

        return transferred;
    }

    /**
     * Fill the destination tank with this tank
     *
     * @param dest    The destination tank
     * @param max     The maximum amount of fluid that can be transferred
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of fluid that can be transferred when simulating, or the actual amount of fluid that has been transferred
     */
    default int fill(ITank dest, int max, TransferContext context) {
        return dest.drain(this, max, context);
    }
}
