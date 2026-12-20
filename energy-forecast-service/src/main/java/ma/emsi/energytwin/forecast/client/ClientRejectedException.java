package ma.emsi.energytwin.forecast.client;

/** A downstream service answered with a 4xx: a business error, not an outage (never retried, never trips the breaker). */
public class ClientRejectedException extends RuntimeException {
    private final int status;

    public ClientRejectedException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() { return status; }
}
