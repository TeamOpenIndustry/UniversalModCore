package cam72cam.mod.energy;

import cam72cam.mod.resource.TransferContext;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.ApiStatus;

public interface IEnergy {
    @ApiStatus.Internal
    static IEnergy from(EnergyHandler internal) {
        return new IEnergy() {
            @Override
            public int receive(int desired, TransferContext context) {
                try (Transaction tx = context.open()) {
                    return internal.insert(desired, tx);
                }
            }

            @Override
            public int extract(int desired, TransferContext context) {
                try (Transaction tx = context.open()) {
                    return internal.extract(desired, tx);
                }
            }

            @Override
            public int getCurrent() {
                return internal.getAmountAsInt();
            }

            @Override
            public int getMax() {
                return internal.getCapacityAsInt();
            }
        };
    }

    /**
     * Receive energy from other sources
     * @param desired Desired amount of energy that should be received
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of energy that can be received when simulating, or the actual amount of energy that has been received
     */
    int receive(int desired, TransferContext context);

    /**
     * Extract energy from this source
     * @param desired Desired amount of energy that should be extracted
     * @param context Whether to actually perform the change or not
     * @return The maximum amount of energy that can be extracted when simulating, or the actual amount of energy that has been extracted
     */
    int extract(int desired, TransferContext context);

    /**
     * Get the amount of energy stored within
     * @return Current amount of energy stored inside the storage
     */
    int getCurrent();

    /**
     * Get the maximum amount of energy that can be held
     * @return Maximum amount of energy that can be stored inside the storage
     */
    int getMax();
}
