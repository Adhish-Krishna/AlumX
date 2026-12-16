package psgtech.cse.linkedindataextractor.core.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.Company;

public interface CompanyRepository extends JpaRepository<Company, UUID> {
}
