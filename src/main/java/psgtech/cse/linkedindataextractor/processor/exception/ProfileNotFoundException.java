package psgtech.cse.linkedindataextractor.processor.exception;

public class ProfileNotFoundException extends LinkedInApiException {
    public ProfileNotFoundException(String message) {
        super("PROFILE_NOT_FOUND", message);
    }
}
