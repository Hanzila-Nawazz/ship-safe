package edu.nust.seecs.shipsafe.github;

/**
 * Signals a controlled failure when communicating with the GitHub Actions REST API.
 */
public final class GitHubAdapterException extends RuntimeException {

    private final int statusCode;

    /**
     * Creates an exception with an HTTP status code (or {@code -1} for transport errors).
     *
     * @param statusCode HTTP status code or {@code -1}
     * @param message diagnostic message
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
     */
    public GitHubAdapterException(int statusCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    /**
     * Returns the HTTP status code, or {@code -1} when unavailable.
     *
     * @return status code
     */
    public int statusCode() {
        return statusCode;
    }
}
