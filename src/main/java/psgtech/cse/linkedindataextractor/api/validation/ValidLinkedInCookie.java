package psgtech.cse.linkedindataextractor.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = LinkedInCookieValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidLinkedInCookie {
    String message() default "Cookie must be printable ASCII (max 16384 chars) containing li_at and JSESSIONID";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
