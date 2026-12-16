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
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.CreateRoutingRequest;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.EditRoutingRequest;
import psgtech.cse.linkedindataextractor.api.dto.RoutingDtos.RoutingResponse;
import psgtech.cse.linkedindataextractor.api.service.RoutingService;

@RestController
@RequestMapping("/routing")
public class RoutingController {
    private final RoutingService service;
    public RoutingController(RoutingService service) { this.service = service; }

    @PostMapping("/create")
    public ResponseEntity<RoutingResponse> create(@Valid @RequestBody CreateRoutingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/edit")
    public RoutingResponse edit(@Valid @RequestBody EditRoutingRequest request) { return service.edit(request); }

    @GetMapping
    public List<RoutingResponse> list() { return service.list(); }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
