package cam72cam.mod.model.util;

public class MalformedModelException extends RuntimeException {
    public MalformedModelException(String message) {
        super(message);
    }
    public MalformedModelException(String message, Object... args) {
        super(String.format(message, args));
    }
}
