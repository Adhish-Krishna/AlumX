package com.alumx.linkedindataextractor.core.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.alumx.linkedindataextractor.core.domain.WorkerDailyUsage;

public interface WorkerDailyUsageRepository extends JpaRepository<WorkerDailyUsage, WorkerDailyUsage.Key> {

    List<WorkerDailyUsage> findByIdWorkerIdInAndIdUsageDate(Collection<UUID> workerIds, LocalDate usageDate);
}
