package cam72cam.mod.fluid;

import cam72cam.mod.ModCore;
import cam72cam.mod.item.ItemStack;
import cam72cam.mod.resource.TransferContext;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import org.jetbrains.annotations.ApiStatus;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public interface ITank {
    /**
     * Get a Tank that represents the contents of an itemstack.  Assumes each item can only have a single tank.
     * <p>
     * onUpdate is used for receiving the resultant modified itemstack without actually modifying the input stack (simulate)
     * <p>
     * See ImmersiveRailroading's FreightTank for an example.
     */
    static ITank getTank(ItemStack stack, Consumer<ItemStack> onUpdate) {

        IFluidHandlerItem internal = FluidUtil.getFluidHandler(stack.internal);
        if (internal == null) {
            return null;
        }
        return new ITank() {
            @Override
            public FluidStack getContents() {
                return new FluidStack(internal.getTankProperties()[0].getContents());
            }

            @Override
            public int getCapacity() {
                return internal.getTankProperties()[0].getCapacity();
            }

            @Override
            public boolean allows(Fluid fluid) {
                return internal.getTankProperties()[0].canDrainFluidType(new net.minecraftforge.fluids.FluidStack(fluid.internal, 0)) ||
                        internal.getTankProperties()[0].canFillFluidType(new net.minecraftforge.fluids.FluidStack(fluid.internal, 0));
            }

            @Override
            public int fill(FluidStack fluid, TransferContext context) {
                IFluidHandlerItem temp = FluidUtil.getFluidHandler(stack.copy().internal);
                temp.fill(fluid.internal, true);
                onUpdate.accept(new ItemStack(temp.getContainer()));

                return internal.fill(fluid.internal, !context.simulate);
            }

            @Override
            public FluidStack drain(FluidStack fluid, TransferContext context) {
                IFluidHandlerItem temp = FluidUtil.getFluidHandler(stack.copy().internal);
                temp.drain(fluid.internal, true);
                onUpdate.accept(new ItemStack(temp.getContainer()));

                return new FluidStack(internal.drain(fluid.internal, !context.simulate));
            }
        };
    }

    @ApiStatus.Internal
    static List<ITank> getTank(IFluidHandler internal) {
        return Arrays.stream(internal.getTankProperties()).map(properties -> new ITank() {
            @Override
            public FluidStack getContents() {
                return new FluidStack(properties.getContents());
            }

            @Override
            public int getCapacity() {
                return properties.getCapacity();
            }

            @Override
            public boolean allows(Fluid fluid) {
                return properties.canDrainFluidType(new net.minecraftforge.fluids.FluidStack(fluid.internal, 0)) ||
                        properties.canFillFluidType(new net.minecraftforge.fluids.FluidStack(fluid.internal, 0));
            }

            @Override
            public int fill(FluidStack fluid, TransferContext context) {
                // BUG: This is a pretty fundamental problem with how forge's fluid API works.
                // IFluidHandler should really expose a list of distinct tanks
                return internal.fill(fluid.internal, !context.simulate);
            }

            @Override
            public FluidStack drain(FluidStack fluid, TransferContext context) {
                // BUG: This is a pretty fundamental problem with how forge's fluid API works.
                // IFluidHandler should really expose a list of distinct tanks
                return new FluidStack(internal.drain(fluid.internal, !context.simulate));
            }
        }).collect(Collectors.toList());
    }

    /** 
     * Get the current state of fluids within this tank
     * @return The original fluid stack this tank is holding
     */
    FluidStack getContents();

    /** 
     * Get the maximum capacity of this tank
     * @return Maximum amount of fluid that can be stored in this tank
     */
    int getCapacity();

    /**
     * Determine if a fluid is acceptable to this tank
     * @param fluid
     * @return {@code true} if this tank should can the fluid as content, otherwise {@code false}
     */
    boolean allows(Fluid fluid);

    /**
     * Fill this tank with the type and amount of the given stack
     * @param fluid The fluid stack denoting the type and amount of fluid to be transferred
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of fluid that can be inserted when simulating, or the actual amount of fluid that has been inserted into the tank
     */
    int fill(FluidStack fluid, TransferContext context);

    /**
     * Drain this tank with the type and amount of the given stack
     * @param fluid The fluid stack denoting the type and amount of fluid to be transferred
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of fluid that can be extracted when simulating, or the actual amount of fluid that has been extracted from the tank
     */
    FluidStack drain(FluidStack fluid, TransferContext context);

    /**
     * Drain fluid from source tank into this tank
     * @param source The source tank
     * @param max The maximum amount of fluid that can be transferred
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
        FluidStack allowedTransfer = source.drain(new FluidStack(source.getContents().getFluid(), maxTransfer), TransferContext.SIMULATE);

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
        FluidStack check = source.drain(new FluidStack(source.getContents().getFluid(), transferred), TransferContext.EXECUTE);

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
     * @param dest The destination tank
     * @param max The maximum amount of fluid that can be transferred
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of fluid that can be transferred when simulating, or the actual amount of fluid that has been transferred
     */
    default int fill(ITank dest, int max, TransferContext context) {
        return dest.drain(this, max, context);
    }
}
