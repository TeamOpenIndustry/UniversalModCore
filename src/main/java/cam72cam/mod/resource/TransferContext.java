package cam72cam.mod.resource;

import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Defines the action and context when transferring items, fluid and energy
 * <p>
 * External implementors are expected to pass instances of this class back to UMC instead of attempting to handle, as the logic differs vastly across versions
 */
public class TransferContext implements AutoCloseable{
    /**
     * Do not commit the transaction
     * <p>
     * Useful when querying if a transaction can be fully performed
     */
    public static final TransferContext SIMULATE = new TransferContext(true, null);
    /**
     * Commit the transaction
     */
    public static final TransferContext EXECUTE = new TransferContext(false, null);

    @ApiStatus.Internal
    public final boolean simulate;

    @ApiStatus.Internal
    @Nullable
    public final TransactionContext internal;

    private TransferContext(boolean simulate, TransactionContext context) {
        this.simulate = simulate;
        this.internal = context;
    }

    @ApiStatus.Internal
    public static TransferContext of(boolean simulate) {
        return simulate ? SIMULATE : EXECUTE;
    }

    @ApiStatus.Internal
    public static TransferContext of(@NonNull TransactionContext context) {
        Objects.requireNonNull(context);
        return new TransferContext(false,  context);
    }

    private static Transaction prev;

    @ApiStatus.Internal
    public Transaction open() {
        if (prev != null) {
            throw new IllegalStateException("Recursed transfer is not supported in UMC");
        }

        if (this.internal != null) {
            prev = Transaction.open(this.internal);
        }
        prev = Transaction.openRoot();
        return prev;
    }

    @ApiStatus.Internal
    public void close() {
        Objects.requireNonNull(prev, "Must call open and close in pairs");
        if (!this.simulate) {
            prev.commit();
        }
        prev.close();
    }
}
