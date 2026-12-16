package psgtech.cse.linkedindataextractor.api.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import psgtech.cse.linkedindataextractor.api.dto.IngestDtos.IngestItemResult;
import psgtech.cse.linkedindataextractor.api.dto.IngestDtos.IngestRequest;
import psgtech.cse.linkedindataextractor.api.dto.IngestDtos.IngestResponse;
import psgtech.cse.linkedindataextractor.api.validation.LinkedInUrlValidator;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.Note;
import psgtech.cse.linkedindataextractor.core.domain.OutboxEvent;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.NoteRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class IngestService {

    private final AlumniRepository alumniRepository;
    private final NoteRepository noteRepository;
    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final int maxCsvRows;
    private final long maxCsvBytes;

    public IngestService(
            AlumniRepository alumniRepository,
            NoteRepository noteRepository,
            OutboxEventRepository outboxRepository,
            ObjectMapper objectMapper,
            @Value("${app.ingest.max-csv-rows:1000}") int maxCsvRows,
            @Value("${app.ingest.max-csv-bytes:2097152}") long maxCsvBytes) {
        this.alumniRepository = alumniRepository;
        this.noteRepository = noteRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.maxCsvRows = maxCsvRows;
        this.maxCsvBytes = maxCsvBytes;
    }

    @Transactional
    public IngestResponse ingestSingle(IngestRequest request) {
        return ingestBatch(List.of(request));
    }

    @Transactional
    public IngestResponse ingestBatch(List<IngestRequest> requests) {
        List<NormalizedIngest> normalized = new ArrayList<>(requests.size());
        Set<String> uniqueSlugs = new HashSet<>();

        for (IngestRequest req : requests) {
            String slug = LinkedInUrlValidator.extractCanonicalSlug(req.url());
            normalized.add(new NormalizedIngest(slug, req.scheduled(), req.notes()));
            uniqueSlugs.add(slug);
        }

        Map<String, Alumni> existingBySlug = new HashMap<>();
        for (Alumni existing : alumniRepository.findAllByUrlIn(uniqueSlugs)) {
            existingBySlug.put(existing.getUrl(), existing);
        }

        List<Alumni> newAlumni = new ArrayList<>();
        List<Note> newNotes = new ArrayList<>();
        List<OutboxEvent> newOutboxEvents = new ArrayList<>();
        List<IngestItemResult> results = new ArrayList<>(normalized.size());
        Set<String> seenInBatch = new HashSet<>();

        int created = 0;
        int duplicates = 0;

        for (NormalizedIngest item : normalized) {
            Alumni existing = existingBySlug.get(item.slug());
            if (existing != null) {
                duplicates++;
                results.add(new IngestItemResult(
                        existing.getUrl(),
                        existing.getFullLinkedInUrl(),
                        existing.getStatus().name(),
                        true));
                continue;
            }
            if (!seenInBatch.add(item.slug())) {
                duplicates++;
                results.add(new IngestItemResult(
                        item.slug(),
                        "https://www.linkedin.com/in/" + item.slug(),
                        AlumniStatus.SCHEDULED.name(),
                        true));
                continue;
            }

            Alumni alumni = new Alumni(item.slug(), AlumniStatus.SCHEDULED, item.scheduled());
            newAlumni.add(alumni);

            if (item.notes() != null) {
                for (String noteText : item.notes()) {
                    newNotes.add(new Note(alumni, noteText.trim()));
                }
            }

            newOutboxEvents.add(new OutboxEvent(
                    "ALUMNI",
                    item.slug(),
                    "ALUMNI_INGESTED",
                    serializeOutboxPayload(item.slug(), item.scheduled())));

            created++;
            results.add(new IngestItemResult(
                    item.slug(),
                    alumni.getFullLinkedInUrl(),
                    AlumniStatus.SCHEDULED.name(),
                    false));
        }

        if (!newAlumni.isEmpty()) {
            alumniRepository.saveAll(newAlumni);
            if (!newNotes.isEmpty()) {
                noteRepository.saveAll(newNotes);
            }
            outboxRepository.saveAll(newOutboxEvents);
        }

        return new IngestResponse(results, created, duplicates);
    }

    @Transactional
    public IngestResponse ingestCsv(MultipartFile file) {
        validateCsvFile(file);
        List<IngestRequest> requests = parseCsv(file);
        return ingestBatch(requests);
    }

    private void validateCsvFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("EMPTY_CSV", "CSV file must not be empty");
        }
        if (file.getSize() > maxCsvBytes) {
            throw new BadRequestException("CSV_TOO_LARGE", "CSV file exceeds maximum size");
        }
        String contentType = file.getContentType();
        String filename = file.getOriginalFilename();
        boolean validType = (contentType != null && (contentType.contains("csv") || contentType.equals("text/plain")))
                || (filename != null && filename.toLowerCase().endsWith(".csv"));
        if (!validType) {
            throw new BadRequestException("INVALID_CSV_TYPE", "File must be a valid CSV");
        }
    }

    private List<IngestRequest> parseCsv(MultipartFile file) {
        List<IngestRequest> requests = new ArrayList<>();
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setTrim(true)
                .build();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)));
             CSVParser parser = format.parse(reader)) {

            if (!parser.getHeaderMap().containsKey("url") && !parser.getHeaderMap().containsKey("URL")) {
                throw new BadRequestException("MISSING_CSV_COLUMN", "CSV must contain a 'url' header column");
            }

            for (CSVRecord record : parser) {
                if (requests.size() >= maxCsvRows) {
                    throw new BadRequestException(
                            "CSV_ROW_LIMIT_EXCEEDED",
                            "CSV exceeds maximum allowed rows (" + maxCsvRows + ")");
                }
                String url = record.get("url");
                Instant scheduled = null;
                if (record.isMapped("scheduled") && !record.get("scheduled").isBlank()) {
                    try {
                        scheduled = Instant.parse(record.get("scheduled").trim());
                    } catch (DateTimeParseException ex) {
                        throw new BadRequestException(
                                "INVALID_SCHEDULED_TIMESTAMP",
                                "Invalid ISO-8601 timestamp at CSV row " + record.getRecordNumber());
                    }
                }
                List<String> notes = null;
                if (record.isMapped("notes") && !record.get("notes").isBlank()) {
                    String rawNote = record.get("notes").trim();
                    if (rawNote.length() > 1000) {
                        throw new BadRequestException(
                                "NOTE_TOO_LONG",
                                "Note exceeds 1000 characters at CSV row " + record.getRecordNumber());
                    }
                    notes = List.of(rawNote);
                }
                requests.add(new IngestRequest(url, scheduled, notes));
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (IOException | IllegalArgumentException ex) {
            throw new BadRequestException("INVALID_CSV", "Unable to parse CSV file");
        }

        if (requests.isEmpty()) {
            throw new BadRequestException("EMPTY_CSV", "CSV contains no data rows");
        }
        return requests;
    }

    private String serializeOutboxPayload(String slug, Instant scheduled) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("slug", slug);
            payload.put("status", AlumniStatus.SCHEDULED.name());
            if (scheduled != null) {
                payload.put("scheduled", scheduled.toString());
            }
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Failed to serialize outbox payload", ex);
        }
    }

    private record NormalizedIngest(String slug, Instant scheduled, List<String> notes) {
    }
}
