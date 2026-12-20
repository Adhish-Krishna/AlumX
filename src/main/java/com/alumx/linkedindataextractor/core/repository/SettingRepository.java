package com.alumx.linkedindataextractor.core.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.alumx.linkedindataextractor.core.domain.Setting;

public interface SettingRepository extends JpaRepository<Setting, UUID> {
    Optional<Setting> findByName(String name);
}
