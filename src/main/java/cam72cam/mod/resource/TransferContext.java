package cam72cam.mod.resource;

import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.function.Function;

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

    @ApiStatus.Internal
    public <T> T withContext(Function<Transaction, T> action) {
        Transaction tx = open();
        if (this.internal != null) {
            return action.apply(tx);
        }
        try {
            T result = action.apply(tx);
            if (!this.simulate) {
                tx.commit();
            }
            return result;
        } finally {
            tx.close();
        }
    }

    @ApiStatus.Internal
    private Transaction open() {
        if (this.internal != null) {
            return (Transaction) this.internal;
        }
        return Transaction.openRoot();
    }
}
