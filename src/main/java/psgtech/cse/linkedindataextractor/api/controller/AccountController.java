package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.AddAccountRequest;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.AccountResponse;
import psgtech.cse.linkedindataextractor.api.dto.AccountDtos.EditAccountRequest;
import psgtech.cse.linkedindataextractor.api.service.AccountService;

@RestController
@RequestMapping("/account")
public class AccountController {
    private final AccountService service;
    public AccountController(AccountService service) { this.service = service; }

    @PostMapping("/add")
    public ResponseEntity<AccountResponse> add(@Valid @RequestBody AddAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.add(request));
    }

    @PutMapping("/edit")
    public AccountResponse edit(@Valid @RequestBody EditAccountRequest request) { return service.edit(request); }

    @GetMapping
    public List<AccountResponse> list() { return service.list(); }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
