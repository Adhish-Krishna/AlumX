package psgtech.cse.linkedindataextractor.processor.exception;

public class QueryRejectedException extends LinkedInApiException {
    public QueryRejectedException(String message) {
        super("QUERY_REJECTED", message);
    }
}
