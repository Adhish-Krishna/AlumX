package psgtech.cse.linkedindataextractor.api.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.CreateRoutingRequest;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.EditRoutingRequest;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.RoutingChainItemRequest;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.RoutingChainItemResponse;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.RoutingResponse;
import psgtech.cse.linkedindataextractor.core.domain.FallbackChain;
import psgtech.cse.linkedindataextractor.core.domain.Routing;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.exception.ConflictException;
import psgtech.cse.linkedindataextractor.core.exception.ResourceNotFoundException;
import psgtech.cse.linkedindataextractor.core.repository.FallbackChainRepository;
import psgtech.cse.linkedindataextractor.core.repository.LinkedInAccountRepository;
import psgtech.cse.linkedindataextractor.core.repository.RoutingRepository;

@Service
public class RoutingService {
    private static final long SINGLE_ROUTING_LOCK = 714923874L;
    private final RoutingRepository routings;
    private final FallbackChainRepository chains;
    private final LinkedInAccountRepository accounts;
    private final JdbcTemplate jdbcTemplate;

    public RoutingService(RoutingRepository routings, FallbackChainRepository chains,
                          LinkedInAccountRepository accounts, JdbcTemplate jdbcTemplate) {
        this.routings = routings;
        this.chains = chains;
        this.accounts = accounts;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public RoutingResponse create(CreateRoutingRequest request) {
        jdbcTemplate.query("SELECT pg_advisory_xact_lock(?)", statement -> statement.setLong(1, SINGLE_ROUTING_LOCK),
                resultSet -> { resultSet.next(); return null; });
        if (routings.count() > 0) {
            throw new ConflictException("ROUTING_ALREADY_EXISTS", "Only one routing chain may exist");
        }
        validateChain(request.chain());
        Routing routing = routings.save(new Routing(request.name().trim()));
        saveChain(routing, request.chain());
        return toResponse(routing);
    }

    @Transactional
    public RoutingResponse edit(EditRoutingRequest request) {
        Routing routing = routings.findById(request.id())
                .orElseThrow(() -> new ResourceNotFoundException("ROUTING_NOT_FOUND", "Routing chain not found"));
        if (routings.existsByNameIgnoreCase(request.name().trim())
                && !routing.getName().equalsIgnoreCase(request.name().trim())) {
            throw new ConflictException("ROUTING_NAME_EXISTS", "A routing chain with this name already exists");
        }
        validateChain(request.chain());
        routing.setName(request.name().trim());
        chains.deleteByRoutingId(routing.getId());
        chains.flush();
        saveChain(routing, request.chain());
        return toResponse(routing);
    }

    @Transactional(readOnly = true)
    public List<RoutingResponse> list() {
        return routings.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public void delete(UUID id) {
        Routing routing = routings.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ROUTING_NOT_FOUND", "Routing chain not found"));
        routings.delete(routing);
    }

    private void validateChain(List<RoutingChainItemRequest> chain) {
        Set<UUID> accountIds = new HashSet<>();
        Set<Integer> positions = new HashSet<>();
        for (RoutingChainItemRequest item : chain) {
            if (!accountIds.add(item.accountId())) {
                throw new BadRequestException("DUPLICATE_ACCOUNT", "An account may appear only once in a fallback chain");
            }
            if (!positions.add(item.position())) {
                throw new BadRequestException("DUPLICATE_POSITION", "Fallback chain positions must be unique");
            }
            if (!accounts.existsById(item.accountId())) {
                throw new ResourceNotFoundException("ACCOUNT_NOT_FOUND", "A fallback account does not exist");
            }
        }
        for (int position = 0; position < chain.size(); position++) {
            if (!positions.contains(position)) {
                throw new BadRequestException("INVALID_POSITIONS", "Fallback positions must be contiguous starting at 0");
            }
        }
    }

    private void saveChain(Routing routing, List<RoutingChainItemRequest> items) {
        List<FallbackChain> entries = items.stream()
                .map(item -> new FallbackChain(accounts.getReferenceById(item.accountId()), routing, item.position()))
                .toList();
        chains.saveAll(entries);
    }

    private RoutingResponse toResponse(Routing routing) {
        List<RoutingChainItemResponse> items = chains.findByRoutingIdOrderByPositionAsc(routing.getId()).stream()
                .map(item -> new RoutingChainItemResponse(item.getAccount().getId(), item.getAccount().getName(), item.getPosition()))
                .toList();
        return new RoutingResponse(routing.getId(), routing.getName(), items, routing.getCreatedAt(), routing.getUpdatedAt());
    }
}
