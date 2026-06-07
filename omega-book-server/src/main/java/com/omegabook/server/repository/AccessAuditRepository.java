package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.omegabook.server.domain.AccessAudit;

public interface AccessAuditRepository extends JpaRepository<AccessAudit, Long>, JpaSpecificationExecutor<AccessAudit> {
}
