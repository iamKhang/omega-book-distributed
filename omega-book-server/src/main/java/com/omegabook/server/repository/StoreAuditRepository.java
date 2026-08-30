package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.omegabook.server.domain.StoreAudit;

public interface StoreAuditRepository extends JpaRepository<StoreAudit, Long> {

	List<StoreAudit> findByStoreIdOrderByCreatedAtDescIdDesc(String storeId);
}
