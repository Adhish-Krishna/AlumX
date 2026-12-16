package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.NoteRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import tools.jackson.databind.ObjectMapper;

class IngestServiceTest {
    @Test
    void rejectsMalformedUtf8Csv() {
        var file = new MockMultipartFile("file", "profiles.csv", "text/csv",
                new byte[] {'u', 'r', 'l', '\n', (byte) 0xC3, (byte) 0x28});
        var service = new IngestService(mock(AlumniRepository.class), mock(NoteRepository.class),
                mock(OutboxEventRepository.class), mock(ObjectMapper.class), 1000, 2_097_152);

        assertThatThrownBy(() -> service.ingestCsv(file))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Unable to parse CSV file");
    }
}
