package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.Company;
import psgtech.cse.linkedindataextractor.core.domain.Position;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.NoteRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;

@ExtendWith(MockitoExtension.class)
class ProfileServiceExportTest {

    @Mock private AlumniRepository alumniRepository;
    @Mock private PositionRepository positionRepository;
    @Mock private NoteRepository noteRepository;
    @Mock private OutboxEventRepository outboxEventRepository;

    private ProfileService service;

    @BeforeEach
    void setUp() {
        service = new ProfileService(
                alumniRepository, positionRepository, noteRepository, outboxEventRepository,
                100, 25, 500);
    }

    @Test
    void exportsOnlyFinishedProfilesInExactFormat() throws Exception {
        Alumni alumni = new Alumni("ajayrajakumar", AlumniStatus.FINISHED, null);
        alumni.setName("Ajaykumar Rajakumar");
        alumni.setProfilePic("https://media.licdn.com/pic.jpg");
        alumni.setEducation("PSG College of Technology - BE, Computer Science & Engineering");
        alumni.setPsgCse(true);
        alumni.setYear(2007);

        Company company = new Company("eShipz", null);
        Position pos = new Position(alumni, company, "Co-Founder", true);

        when(alumniRepository.findByStatusOrderByCreatedAtDesc(eq(AlumniStatus.FINISHED), eq(PageRequest.of(0, 100))))
                .thenReturn(new PageImpl<>(List.of(alumni)));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("ajayrajakumar")))
                .thenReturn(List.of(pos));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        service.exportCsv(out);
        String csv = out.toString(StandardCharsets.UTF_8);

        verify(alumniRepository).findByStatusOrderByCreatedAtDesc(AlumniStatus.FINISHED, PageRequest.of(0, 100));
        assertThat(csv).startsWith(
                "Name,Profile Pic,Latest Company,Latest Position,Education,PSG CSE,PSG Year,LinkedIn URL");
        assertThat(csv).contains(
                "Ajaykumar Rajakumar,https://media.licdn.com/pic.jpg,eShipz,Co-Founder,"
                        + "\"PSG College of Technology - BE, Computer Science & Engineering\","
                        + "Yes,2007,https://www.linkedin.com/in/ajayrajakumar/");
    }
}
