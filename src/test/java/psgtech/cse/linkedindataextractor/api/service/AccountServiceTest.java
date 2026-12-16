package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.AddAccountRequest;
import psgtech.cse.linkedindataextractor.core.domain.LinkedInAccount;
import psgtech.cse.linkedindataextractor.core.domain.RateLimitInterval;
import psgtech.cse.linkedindataextractor.core.repository.LinkedInAccountRepository;
import psgtech.cse.linkedindataextractor.core.security.AesGcmCryptoService;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {
    @Mock LinkedInAccountRepository accounts;

    @Test
    void storesCookieAndUserAgentEncryptedAndDoesNotReturnThem() {
        AesGcmCryptoService crypto = new AesGcmCryptoService(
                java.util.Base64.getEncoder().encodeToString(new byte[32]));
        AccountService service = new AccountService(accounts, crypto);
        when(accounts.existsByNameIgnoreCase("primary")).thenReturn(false);
        when(accounts.save(any(LinkedInAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.add(new AddAccountRequest("primary",
                "li_at=secret; JSESSIONID=\"ajax:123\"", "Mozilla/5.0", 30, RateLimitInterval.DAY));

        assertThat(response.name()).isEqualTo("primary");
        assertThat(Arrays.stream(response.getClass().getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName).toList())
                .doesNotContain("cookie", "userAgent");
        var stored = org.mockito.ArgumentCaptor.forClass(LinkedInAccount.class);
        org.mockito.Mockito.verify(accounts).save(stored.capture());
        assertThat(stored.getValue().getCookie()).startsWith("v1:").doesNotContain("secret");
        assertThat(crypto.decrypt(stored.getValue().getCookie(),
                "linked_in_accounts:" + stored.getValue().getId() + ":cookie"))
                .isEqualTo("li_at=secret; JSESSIONID=\"ajax:123\"");
        assertThat(crypto.decrypt(stored.getValue().getUserAgent(),
                "linked_in_accounts:" + stored.getValue().getId() + ":user_agent")).isEqualTo("Mozilla/5.0");
    }
}
