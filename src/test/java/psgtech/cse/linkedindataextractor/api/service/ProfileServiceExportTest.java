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
import psgtech.cse.linkedindataextractor.core.domain.Note;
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
    void exportsOnlyFinishedProfilesWithQuotedMultiValuesAndNotes() throws Exception {
        Alumni alumni = new Alumni("ajayrajakumar", AlumniStatus.FINISHED, null);
        alumni.setName("Ajaykumar Rajakumar");
        alumni.setProfilePic("https://media.licdn.com/pic.jpg");
        alumni.setEducation("PSG College of Technology - BE, Computer Science & Engineering");
        alumni.setFilterMatched(true);
        alumni.setYear(2007);

        Company c1 = new Company("eShipz", null);
        Company c2 = new Company("Infosys", null);
        Position pos1 = new Position(alumni, c1, "Co-Founder", true);
        Position pos2 = new Position(alumni, c2, "Systems Engineer", false);

        Note n1 = new Note(alumni, "Batch 2007");
        Note n2 = new Note(alumni, "Verified");

        when(alumniRepository.findByStatusOrderByCreatedAtDesc(eq(AlumniStatus.FINISHED), eq(PageRequest.of(0, 100))))
                .thenReturn(new PageImpl<>(List.of(alumni)));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("ajayrajakumar")))
                .thenReturn(List.of(pos2, pos1));
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("ajayrajakumar")))
                .thenReturn(List.of(n1, n2));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        service.exportCsv(out);
        String csv = out.toString(StandardCharsets.UTF_8);

        verify(alumniRepository).findByStatusOrderByCreatedAtDesc(AlumniStatus.FINISHED, PageRequest.of(0, 100));
        assertThat(csv).startsWith(
                "Name,Profile Pic,Latest Company,Latest Position,Education,Filter,Year,LinkedIn URL,notes");
        assertThat(csv).contains(
                "Ajaykumar Rajakumar,https://media.licdn.com/pic.jpg,"
                        + "\"eShipz, Infosys\",\"Co-Founder, Systems Engineer\","
                        + "\"PSG College of Technology - BE, Computer Science & Engineering\","
                        + "Yes,2007,https://www.linkedin.com/in/ajayrajakumar/,\"Batch 2007, Verified\"");
    }
}
