package cam72cam.mod.resource;

public class TransferContext {
    public static final TransferContext SIMULATE = new TransferContext(true);
    public static final TransferContext EXECUTE = new TransferContext(false);

    public final boolean simulate;

    private TransferContext(boolean simulate) {
        this.simulate = simulate;
    }

    public static TransferContext of(boolean simulate) {
        return simulate ? SIMULATE : EXECUTE;
    }
}
