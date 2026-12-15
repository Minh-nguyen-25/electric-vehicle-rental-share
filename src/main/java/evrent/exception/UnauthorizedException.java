package evrent.exception;

/** Caller is not authenticated for the requested operation (HTTP 401). */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
