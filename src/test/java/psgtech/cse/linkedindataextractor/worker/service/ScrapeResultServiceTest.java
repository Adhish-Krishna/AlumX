package psgtech.cse.linkedindataextractor.worker.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import psgtech.cse.linkedindataextractor.core.domain.*;
import psgtech.cse.linkedindataextractor.core.repository.*;
import psgtech.cse.linkedindataextractor.worker.dto.ScrapeResult;

@ExtendWith(MockitoExtension.class)
class ScrapeResultServiceTest {
 @Mock AlumniRepository alumni; @Mock CompanyRepository companies; @Mock PositionRepository positions;
 @InjectMocks ScrapeResultService service;
 @Test void failedResultMarksProfileFailedWithSanitizedError() {
  Alumni a=new Alumni("ada", AlumniStatus.PROCESSING, null); when(alumni.findById("ada")).thenReturn(Optional.of(a));
  service.apply(new ScrapeResult("ada", false, "HTTP\nsecret", null,null,null,null,null,null));
  assertThat(a.getStatus()).isEqualTo(AlumniStatus.FAILED); assertThat(a.getError()).isEqualTo("HTTPsecret");
 }
 @Test void successfulResultPersistsProfileAndPosition() {
  Alumni a=new Alumni("ada", AlumniStatus.PROCESSING, Instant.now()); when(alumni.findById("ada")).thenReturn(Optional.of(a));
  when(companies.save(any())).thenAnswer(i->i.getArgument(0));
  service.apply(new ScrapeResult("ada", true, null,"Ada","https://img.test/a", "PSG",2020,true,
    java.util.List.of(new ScrapeResult.CompanyResult("Acme","https://img.test/c","Engineer",true))));
  assertThat(a.getStatus()).isEqualTo(AlumniStatus.FINISHED); assertThat(a.getFilterMatched()).isTrue();
  verify(positions).save(any(Position.class));
 }
}
