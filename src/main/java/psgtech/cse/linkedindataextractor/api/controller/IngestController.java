package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import psgtech.cse.linkedindataextractor.api.dto.IngestDtos.BatchIngestRequest;
import psgtech.cse.linkedindataextractor.api.dto.IngestDtos.IngestRequest;
import psgtech.cse.linkedindataextractor.api.dto.IngestDtos.IngestResponse;
import psgtech.cse.linkedindataextractor.api.service.IngestService;

@RestController
@RequestMapping("/ingest")
public class IngestController {

    private final IngestService ingestService;

    public IngestController(IngestService ingestService) {
        this.ingestService = ingestService;
    }

    @PostMapping
    public ResponseEntity<IngestResponse> ingestSingle(@Valid @RequestBody IngestRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ingestService.ingestSingle(request));
    }

    @PostMapping("/batch")
    public ResponseEntity<IngestResponse> ingestBatch(@Valid @RequestBody BatchIngestRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ingestService.ingestBatch(request.profiles()));
    }

    @PostMapping(value = "/csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<IngestResponse> ingestCsv(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ingestService.ingestCsv(file));
    }
}
