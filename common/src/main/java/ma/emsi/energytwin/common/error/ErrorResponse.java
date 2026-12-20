package ma.emsi.energytwin.common.error;

import java.time.Instant;

/** Common error body of every service: {timestamp, status, error, message, path}. */
public record ErrorResponse(Instant timestamp, int status, String error, String message, String path) {
    public static ErrorResponse of(int status, String error, String message, String path) {
        return new ErrorResponse(Instant.now(), status, error, message, path);
    }
}
