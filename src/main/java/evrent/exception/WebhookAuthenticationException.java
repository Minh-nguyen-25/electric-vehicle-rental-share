package evrent.exception;

/** Raised when an inbound webhook carries a missing/invalid secret or the secret is not configured (HTTP 401). */
public class WebhookAuthenticationException extends RuntimeException {
    public WebhookAuthenticationException(String message) {
        super(message);
    }
}
