package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.AccountResponse;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.AddAccountRequest;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.EditAccountRequest;
import psgtech.cse.linkedindataextractor.core.domain.FallbackChain;
import psgtech.cse.linkedindataextractor.core.domain.LinkedInAccount;
import psgtech.cse.linkedindataextractor.core.domain.RateLimitInterval;
import psgtech.cse.linkedindataextractor.core.domain.Routing;
import psgtech.cse.linkedindataextractor.core.repository.FallbackChainRepository;
import psgtech.cse.linkedindataextractor.core.repository.LinkedInAccountRepository;
import psgtech.cse.linkedindataextractor.core.repository.NotificationRepository;
import psgtech.cse.linkedindataextractor.core.repository.RoutingRepository;
import psgtech.cse.linkedindataextractor.core.security.AesGcmCryptoService;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock private LinkedInAccountRepository accounts;
    @Mock private NotificationRepository notifications;
    @Mock private RoutingRepository routings;
    @Mock private FallbackChainRepository chains;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private AesGcmCryptoService crypto;

    private AccountService service;

    @BeforeEach
    void setUp() {
        service = new AccountService(accounts, notifications, routings, chains, jdbcTemplate, crypto);
    }

    @Test
    void addAutoEnrollsAccountIntoDefaultFallbackChain() {
        when(accounts.existsByNameIgnoreCase("primary")).thenReturn(false);
        when(crypto.encrypt(any(), any())).thenReturn("enc");
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(routings.findAll()).thenReturn(List.of());
        when(routings.save(any(Routing.class))).thenAnswer(inv -> inv.getArgument(0));
        when(chains.findByRoutingIdOrderByPositionAsc(any())).thenReturn(List.of());

        AccountResponse res = service.add(new AddAccountRequest(
                "primary",
                "li_at=abc; JSESSIONID=\"ajax:1\"",
                "Mozilla/5.0",
                30,
                RateLimitInterval.DAY));

        assertThat(res.name()).isEqualTo("primary");
        ArgumentCaptor<FallbackChain> captor = ArgumentCaptor.forClass(FallbackChain.class);
        verify(chains).save(captor.capture());
        assertThat(captor.getValue().getPosition()).isZero();
        assertThat(captor.getValue().getAccount().getName()).isEqualTo("primary");
    }

    @Test
    void editWithoutCredentialChangeKeepsAccountBlocked() {
        UUID id = UUID.randomUUID();
        LinkedInAccount account = new LinkedInAccount(id, "bot-01", "enc-cookie", "enc-ua", 30, RateLimitInterval.DAY);
        account.setBlocked(true);
        account.setConsecutiveErrors(3);
        account.setBlockedAt(Instant.now());
        account.setBlockedReason("LINKEDIN_BLOCKED_999");

        when(accounts.findById(id)).thenReturn(Optional.of(account));
        when(accounts.existsByNameIgnoreCaseAndIdNot("bot-01-renamed", id)).thenReturn(false);
        when(crypto.decrypt("enc-ua", "linked_in_accounts:" + id + ":user_agent")).thenReturn("UA-1");
        when(crypto.encrypt("UA-1", "linked_in_accounts:" + id + ":user_agent")).thenReturn("enc-ua");
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AccountResponse res = service.edit(new EditAccountRequest(
                id, "bot-01-renamed", null, "UA-1", 25, RateLimitInterval.DAY));

        assertThat(res.blocked()).isTrue();
        assertThat(res.consecutiveErrors()).isEqualTo(3);
        verify(notifications, never()).markReadByAccountId(any());
    }

    @Test
    void editWithNewCookieUnblocksAccountAndMarksNotificationsRead() {
        UUID id = UUID.randomUUID();
        LinkedInAccount account = new LinkedInAccount(id, "bot-01", "enc-cookie", "enc-ua", 30, RateLimitInterval.DAY);
        account.setBlocked(true);
        account.setConsecutiveErrors(3);
        account.setBlockedAt(Instant.now());
        account.setBlockedReason("LINKEDIN_BLOCKED_999");

        when(accounts.findById(id)).thenReturn(Optional.of(account));
        when(accounts.existsByNameIgnoreCaseAndIdNot("bot-01", id)).thenReturn(false);
        when(crypto.decrypt("enc-cookie", "linked_in_accounts:" + id + ":cookie"))
                .thenReturn("li_at=old; JSESSIONID=\"ajax:1\"");
        when(crypto.encrypt("li_at=new; JSESSIONID=\"ajax:2\"", "linked_in_accounts:" + id + ":cookie"))
                .thenReturn("enc-cookie-2");
        when(crypto.decrypt("enc-ua", "linked_in_accounts:" + id + ":user_agent")).thenReturn("UA-1");
        when(crypto.encrypt("UA-1", "linked_in_accounts:" + id + ":user_agent")).thenReturn("enc-ua");
        when(accounts.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AccountResponse res = service.edit(new EditAccountRequest(
                id, "bot-01", "li_at=new; JSESSIONID=\"ajax:2\"", "UA-1", 30, RateLimitInterval.DAY));

        assertThat(res.blocked()).isFalse();
        assertThat(res.consecutiveErrors()).isZero();
        verify(notifications).markReadByAccountId(id);
    }
}
