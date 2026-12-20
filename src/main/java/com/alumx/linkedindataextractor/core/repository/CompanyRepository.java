package com.alumx.linkedindataextractor.core.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.alumx.linkedindataextractor.core.domain.Company;

public interface CompanyRepository extends JpaRepository<Company, UUID> {
}
