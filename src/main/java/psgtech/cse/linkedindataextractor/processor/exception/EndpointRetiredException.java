package psgtech.cse.linkedindataextractor.processor.exception;

public class EndpointRetiredException extends LinkedInApiException {
    public EndpointRetiredException(String message) {
        super("ENDPOINT_RETIRED", message);
    }
}
