package psgtech.cse.linkedindataextractor.api.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.LoginRequest;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.SetupRequest;

class AuthDtosValidationTest {
    @Test
    void rejectsLoginUsernamesOutsideSetupFormat() {
        assertInvalidField(new LoginRequest("bad name", "password"), "userName");
    }

    @Test
    void rejectsExtremelyLongSetupUsername() {
        assertInvalidField(new SetupRequest("u".repeat(1000), "Strongpass1"), "userName");
    }

    @Test
    void rejectsExtremelyLongLoginUsername() {
        assertInvalidField(new LoginRequest("u".repeat(1000), "password"), "userName");
    }

    @Test
    void rejectsSetupPasswordLongerThanMaximum() {
        assertInvalidField(new SetupRequest("admin", "A1" + "x".repeat(127)), "password");
    }

    @Test
    void rejectsLoginPasswordLongerThanMaximum() {
        assertInvalidField(new LoginRequest("admin", "A1" + "x".repeat(127)), "password");
    }

    @Test
    void rejectsSetupPasswordWithoutNumber() {
        assertInvalidField(new SetupRequest("admin", "letters-only"), "password");
    }

    private static void assertInvalidField(Object request, String field) {
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var violations = validatorFactory.getValidator().validate(request);
            assertThat(violations).anySatisfy(violation ->
                    assertThat(violation.getPropertyPath().toString()).isEqualTo(field));
        }
    }
}
