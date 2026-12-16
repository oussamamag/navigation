package com.navigation.apron.repository;

import com.navigation.apron.domain.ApronLog;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ApronLogRepository
    extends JpaRepository<ApronLog, UUID>, JpaSpecificationExecutor<ApronLog> {
}
