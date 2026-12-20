package edu.nust.seecs.shipsafe.github;

/**
 * Signals a controlled failure when communicating with the GitHub Actions REST API.
 */
public final class GitHubAdapterException extends RuntimeException {

    /** HTTP status or -1 for transport failures. */
    private final int statusCode;

    /**
     * Creates an exception with an HTTP status code (or {@code -1} for transport errors).
     *
     * @param statusCode HTTP status code or {@code -1}
     * @param message diagnostic message
     * @implNote Precondition: status code describes the response or transport failure. Postcondition: status and message are stored.
     */
    public GitHubAdapterException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    /**
     * Creates an exception wrapping a transport or I/O cause.
     *
     * @param statusCode HTTP status code or {@code -1}
     * @param message diagnostic message
     * @param cause underlying cause
     * @implNote Precondition: status code describes the response or transport failure. Postcondition: status, message and cause are stored.
     */
    public GitHubAdapterException(int statusCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    /**
     * Returns the HTTP status code, or {@code -1} when unavailable.
     *
     * @return status code
     * @implNote Precondition: none. Postcondition: returns the stored status.
     */
    public int statusCode() {
        return statusCode;
    }
}
