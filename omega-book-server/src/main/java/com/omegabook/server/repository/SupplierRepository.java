package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Supplier;

public interface SupplierRepository extends JpaRepository<Supplier, String> {

	@Query("select max(s.supplierId) from Supplier s where s.supplierId like concat(:prefix, '%') "
			+ "and length(s.supplierId) = :length")
	String findMaxId(String prefix, int length);
}
