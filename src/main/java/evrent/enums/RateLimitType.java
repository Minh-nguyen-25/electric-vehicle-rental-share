package evrent.enums;

public enum RateLimitType {
    /** Client IP (the socket peer; proxies are trusted only via server.forward-headers-strategy). */
    IP,
    /** Client IP plus request URI. */
    IP_AND_ENDPOINT,
    /** The email / login identifier in the request body; falls back to IP. */
    EMAIL,
    /** The authenticated user; falls back to IP. */
    USER
}
