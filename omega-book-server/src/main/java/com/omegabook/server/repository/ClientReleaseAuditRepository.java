package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.omegabook.server.domain.ClientReleaseAudit;

public interface ClientReleaseAuditRepository extends JpaRepository<ClientReleaseAudit, Long> {
}
