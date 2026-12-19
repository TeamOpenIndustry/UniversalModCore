package cam72cam.mod.resource;

import org.jetbrains.annotations.ApiStatus;

/**
 * Defines the action and context when transferring items, fluid and energy
 */
public class TransferContext {
    /**
     * Discard the transaction, where the returned value can be used as querying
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

    public static TransferContext of(boolean simulate) {
        return simulate ? SIMULATE : EXECUTE;
    }
}
