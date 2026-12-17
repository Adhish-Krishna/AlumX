package psgtech.cse.linkedindataextractor.worker;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.worker.service.OutboxPublisher;
import psgtech.cse.linkedindataextractor.worker.service.ScrapeResultConsumer;

@SpringBootTest
@TestPropertySource(properties = {"spring.task.scheduling.enabled=false", "spring.datasource.url=jdbc:postgresql://localhost:5432/postgres?sslmode=disable", "spring.datasource.username=postgres", "spring.datasource.password=local_test_only", "spring.data.redis.url=redis://localhost:6379", "app.security.aes-master-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "app.security.jwt-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="})
class WorkerIntegrationTest {
 @Autowired JdbcTemplate jdbc;
 @Autowired StringRedisTemplate redis;
 @Autowired OutboxPublisher publisher;
 @Autowired ScrapeResultConsumer consumer;

 @Test void pendingOutboxPublishesToStreamAndMarksProcessing() {
  String username="worker-it-"+java.util.UUID.randomUUID().toString().substring(0,8);
  try {
   jdbc.update("INSERT INTO alumni(url,status) VALUES (?, 'PENDING')", username);
   jdbc.update("INSERT INTO outbox(aggregate_type,aggregate_id,event_type,payload,status) VALUES ('ALUMNI',?,'INGEST','{}','PENDING')", username);
   assertThat(publisher.publishPending(10)).isEqualTo(1);
   assertThat(jdbc.queryForObject("SELECT status FROM alumni WHERE url=?", String.class, username)).isEqualTo(AlumniStatus.PROCESSING.name());
   assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM outbox WHERE aggregate_id=?", Integer.class, username)).isZero();
  } finally { jdbc.update("DELETE FROM outbox WHERE aggregate_id=?", username); jdbc.update("DELETE FROM alumni WHERE url=?", username); }
 }

 @Test void redisResultConsumerPersistsFailureResult() {
  String username="worker-it-"+java.util.UUID.randomUUID().toString().substring(0,8);
  try {
   jdbc.update("INSERT INTO alumni(url,status) VALUES (?, 'PROCESSING')", username);
   String stream=ScrapeResultConsumer.STREAM;
   MapRecord<String,String,String> record=StreamRecords.mapBacked(Map.of("username",username,"success","false","error","PROFILE_NOT_FOUND")).withStreamKey(stream);
   redis.opsForStream().add(record);
   consumer.poll();
   assertThat(jdbc.queryForObject("SELECT status FROM alumni WHERE url=?",String.class,username)).isEqualTo("FAILED");
  } finally { jdbc.update("DELETE FROM alumni WHERE url=?", username); }
 }
}
