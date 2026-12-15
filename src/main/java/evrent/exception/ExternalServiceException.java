package evrent.exception;

/** A third-party service (PayOS, VietQR, routing) failed; answered with 502 and a safe message. */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message) {
        super(message);
    }

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
