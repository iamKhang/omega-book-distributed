package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.omegabook.server.domain.SupplierReturn;

public interface SupplierReturnRepository extends JpaRepository<SupplierReturn, String>,
		JpaSpecificationExecutor<SupplierReturn> {
}
