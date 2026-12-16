package psgtech.cse.linkedindataextractor.core.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.Setting;

public interface SettingRepository extends JpaRepository<Setting, UUID> {
    Optional<Setting> findByName(String name);
}
