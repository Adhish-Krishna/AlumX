package psgtech.cse.linkedindataextractor.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = PrintableAsciiValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface PrintableAscii {
    String message() default "Must contain only printable ASCII characters (0x20-0x7E)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
