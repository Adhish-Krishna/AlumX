package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import psgtech.cse.linkedindataextractor.api.dto.SettingsDtos.EditSettingsRequest;
import psgtech.cse.linkedindataextractor.api.dto.SettingsDtos.SettingsResponse;
import psgtech.cse.linkedindataextractor.api.service.SettingsService;

@RestController
@RequestMapping("/settings")
public class SettingsController {
    private final SettingsService service;
    public SettingsController(SettingsService service) { this.service = service; }

    @GetMapping
    public SettingsResponse get() { return service.get(); }

    @PutMapping("/edit")
    public SettingsResponse edit(@Valid @RequestBody EditSettingsRequest request) { return service.edit(request); }
}
