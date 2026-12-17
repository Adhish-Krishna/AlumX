package psgtech.cse.linkedindataextractor.processor.exception;

public class LinkedInRateLimitedException extends LinkedInApiException {
    public LinkedInRateLimitedException(String message) {
        super("RATE_LIMITED_429", message);
    }
}
