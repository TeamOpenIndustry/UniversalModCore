package cam72cam.mod.resource;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.ApiStatus;

/**
 * Defines the action and context when transferring items, fluid and energy
 * <p>
 * External implementors are expected to pass instances of this class back to UMC instead of attempting to handle, as the logic differs vastly across versions
 */
public class TransferContext {
    /**
     * Do not commit the transaction
     * <p>
     * Useful when querying if a transaction can be fully performed
     */
    public static final TransferContext SIMULATE = new TransferContext(true);
    /**
     * Commit the transaction
     */
    public static final TransferContext EXECUTE = new TransferContext(false);

    @ApiStatus.Internal
    public final boolean simulate;

    private TransferContext(boolean simulate) {
        this.simulate = simulate;
    }

    @ApiStatus.Internal
    public static TransferContext of(boolean simulate) {
        return simulate ? SIMULATE : EXECUTE;
    }

    @ApiStatus.Internal
    public static TransferContext of(IFluidHandler.FluidAction action) {
        return action.simulate() ? SIMULATE : EXECUTE;
    }

    @ApiStatus.Internal
    public IFluidHandler.FluidAction toFluidAction() {
        return simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE;
    }
}
