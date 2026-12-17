package psgtech.cse.linkedindataextractor.worker.service;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import psgtech.cse.linkedindataextractor.core.domain.*;
import psgtech.cse.linkedindataextractor.core.repository.*;
@ExtendWith(MockitoExtension.class) class OutboxPublisherTest {
 @Mock OutboxEventRepository outbox; @Mock AlumniRepository alumni; @Mock StringRedisTemplate redis;
 @Test void claimsBatchAndIgnoresAlumniNotPending() {
  OutboxEvent e=new OutboxEvent("ALUMNI","ada","ALUMNI_INGESTED","{}");
  when(outbox.lockPending(5)).thenReturn(List.of(e));
  when(alumni.findById("ada")).thenReturn(Optional.of(new Alumni("ada",AlumniStatus.SCHEDULED,null)));
  assertThat(new OutboxPublisher(outbox,alumni,redis).publishPending(5)).isZero();
  verifyNoInteractions(redis);
 }
}
