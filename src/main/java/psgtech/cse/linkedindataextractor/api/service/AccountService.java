package psgtech.cse.linkedindataextractor.api.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.AddAccountRequest;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.AccountResponse;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.EditAccountRequest;
import psgtech.cse.linkedindataextractor.api.validation.LinkedInCookieValidator;
import psgtech.cse.linkedindataextractor.core.domain.LinkedInAccount;
import psgtech.cse.linkedindataextractor.core.exception.ConflictException;
import psgtech.cse.linkedindataextractor.core.exception.ResourceNotFoundException;
import psgtech.cse.linkedindataextractor.core.repository.LinkedInAccountRepository;
import psgtech.cse.linkedindataextractor.core.repository.NotificationRepository;
import psgtech.cse.linkedindataextractor.core.security.AesGcmCryptoService;

@Service
public class AccountService {
    private final LinkedInAccountRepository accounts;
    private final NotificationRepository notifications;
    private final AesGcmCryptoService crypto;

    public AccountService(
            LinkedInAccountRepository accounts,
            NotificationRepository notifications,
            AesGcmCryptoService crypto) {
        this.accounts = accounts;
        this.notifications = notifications;
        this.crypto = crypto;
    }

    @Transactional
    public AccountResponse add(AddAccountRequest request) {
        String name = request.name().trim();
        if (accounts.existsByNameIgnoreCase(name)) {
            throw new ConflictException("ACCOUNT_NAME_EXISTS", "An account with this name already exists");
        }
        UUID id = UUID.randomUUID();
        LinkedInAccount account = new LinkedInAccount(id, name,
                crypto.encrypt(request.cookie(), aad(id, "cookie")),
                crypto.encrypt(request.userAgent(), aad(id, "user_agent")),
                request.rateLimit(), request.interval());
        return toResponse(accounts.save(account));
    }

    @Transactional
    public AccountResponse edit(EditAccountRequest request) {
        LinkedInAccount account = accounts.findById(request.id())
                .orElseThrow(() -> new ResourceNotFoundException("ACCOUNT_NOT_FOUND", "LinkedIn account not found"));
        if (accounts.existsByNameIgnoreCaseAndIdNot(request.name().trim(), request.id())) {
            throw new ConflictException("ACCOUNT_NAME_EXISTS", "An account with this name already exists");
        }
        account.setName(request.name().trim());
        boolean credentialsChanged = false;

        if (request.cookie() != null && !request.cookie().isBlank()) {
            if (!LinkedInCookieValidator.isValidCookie(request.cookie())) {
                throw new psgtech.cse.linkedindataextractor.core.exception.BadRequestException(
                        "INVALID_COOKIE", "Cookie is malformed");
            }
            String existingCookie = crypto.decrypt(account.getCookie(), aad(account.getId(), "cookie"));
            if (!request.cookie().equals(existingCookie)) {
                credentialsChanged = true;
            }
            account.setCookie(crypto.encrypt(request.cookie(), aad(account.getId(), "cookie")));
        }

        String existingUserAgent = crypto.decrypt(account.getUserAgent(), aad(account.getId(), "user_agent"));
        if (!request.userAgent().equals(existingUserAgent)) {
            credentialsChanged = true;
        }
        account.setUserAgent(crypto.encrypt(request.userAgent(), aad(account.getId(), "user_agent")));

        if (credentialsChanged) {
            account.resetErrorsAndUnblock();
            notifications.markReadByAccountId(account.getId());
        }

        account.setRateLimit(request.rateLimit());
        account.setInterval(request.interval());
        return toResponse(accounts.save(account));
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list() {
        return accounts.findAllByOrderByCreatedAtAsc().stream().map(AccountService::toResponse).toList();
    }

    @Transactional
    public void delete(UUID id) {
        if (!accounts.existsById(id)) {
            throw new ResourceNotFoundException("ACCOUNT_NOT_FOUND", "LinkedIn account not found");
        }
        accounts.deleteById(id);
    }

    private static AccountResponse toResponse(LinkedInAccount account) {
        return new AccountResponse(
                account.getId(),
                account.getName(),
                account.getRateLimit(),
                account.getInterval(),
                account.isBlocked(),
                account.getConsecutiveErrors(),
                account.getBlockedAt(),
                account.getBlockedReason(),
                account.getCreatedAt(),
                account.getUpdatedAt());
    }

    private static String aad(UUID id, String field) {
        return "linked_in_accounts:" + id + ":" + field;
    }
}
