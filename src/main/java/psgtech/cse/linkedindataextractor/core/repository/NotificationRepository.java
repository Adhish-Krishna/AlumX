package psgtech.cse.linkedindataextractor.core.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import psgtech.cse.linkedindataextractor.core.domain.Notification;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    List<Notification> findAllByOrderByCreatedAtDesc();

    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.read = false")
    int markAllRead();

    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.accountId = :accountId AND n.read = false")
    int markReadByAccountId(@Param("accountId") UUID accountId);
}
