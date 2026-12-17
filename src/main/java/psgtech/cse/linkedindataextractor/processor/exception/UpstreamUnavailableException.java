package psgtech.cse.linkedindataextractor.processor.exception;

public class UpstreamUnavailableException extends LinkedInApiException {
    public UpstreamUnavailableException(String message) {
        super("UPSTREAM_UNAVAILABLE", message);
    }

    public UpstreamUnavailableException(String message, Throwable cause) {
        super("UPSTREAM_UNAVAILABLE", message, cause);
    }
}
