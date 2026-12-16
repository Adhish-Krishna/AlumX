package psgtech.cse.linkedindataextractor.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

public class LinkedInCookieValidator implements ConstraintValidator<ValidLinkedInCookie, String> {

    private static final int MAX_COOKIE_LENGTH = 16384;
    private static final Pattern LI_AT_PATTERN = Pattern.compile("(?:^|;\\s*)li_at=[^;\\s]+");
    private static final Pattern JSESSIONID_PATTERN = Pattern.compile("(?:^|;\\s*)JSESSIONID=[^;]+");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return isValidCookie(value);
    }

    public static boolean isValidCookie(String value) {
        if (value == null) {
            return true;
        }
        if (value.isBlank() || value.length() > MAX_COOKIE_LENGTH) {
            return false;
        }
        if (!PrintableAsciiValidator.isPrintableAscii(value)) {
            return false;
        }
        return LI_AT_PATTERN.matcher(value).find() && JSESSIONID_PATTERN.matcher(value).find();
    }
}
