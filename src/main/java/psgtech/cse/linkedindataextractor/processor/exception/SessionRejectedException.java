package psgtech.cse.linkedindataextractor.processor.exception;

public class SessionRejectedException extends LinkedInApiException {
    public SessionRejectedException(String message) {
        super("SESSION_REJECTED", message);
    }
}
