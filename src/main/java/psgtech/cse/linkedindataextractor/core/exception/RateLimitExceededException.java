package psgtech.cse.linkedindataextractor.core.exception;

import org.springframework.http.HttpStatus;

public class RateLimitExceededException extends DomainException {
    public RateLimitExceededException(String errorCode, String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, errorCode, message);
    }
}
