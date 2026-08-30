package com.omegabook.server.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.omegabook.server.domain.SystemSettingAudit;

public interface SystemSettingAuditRepository extends JpaRepository<SystemSettingAudit, Long> {

	Page<SystemSettingAudit> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);
}
