package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.EditRoutingRequest;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.RoutingChainItemRequest;
import psgtech.cse.linkedindataextractor.core.domain.Routing;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.repository.FallbackChainRepository;
import psgtech.cse.linkedindataextractor.core.repository.LinkedInAccountRepository;
import psgtech.cse.linkedindataextractor.core.repository.RoutingRepository;

@ExtendWith(MockitoExtension.class)
class RoutingServiceTest {
    @Mock RoutingRepository routings;
    @Mock FallbackChainRepository chains;
    @Mock LinkedInAccountRepository accounts;
    @Mock JdbcTemplate jdbcTemplate;

    @Test
    void rejectsDuplicateFallbackAccounts() {
        UUID routingId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Routing routing = org.mockito.Mockito.mock(Routing.class);
        when(routings.findById(routingId)).thenReturn(Optional.of(routing));
        when(routing.getName()).thenReturn("chain");
        when(routings.existsByNameIgnoreCase("chain")).thenReturn(true);
        when(accounts.existsById(accountId)).thenReturn(true);
        var item0 = new RoutingChainItemRequest(accountId, 0);
        var item1 = new RoutingChainItemRequest(accountId, 1);

        assertThatThrownBy(() -> new RoutingService(routings, chains, accounts, jdbcTemplate)
                .edit(new EditRoutingRequest(routingId, "chain", List.of(item0, item1))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("only once");
    }
}
