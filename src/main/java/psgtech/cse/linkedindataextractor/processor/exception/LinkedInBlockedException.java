package psgtech.cse.linkedindataextractor.processor.exception;

public class LinkedInBlockedException extends LinkedInApiException {
    public LinkedInBlockedException(String message) {
        super("LINKEDIN_BLOCKED_999", message);
    }
}
