package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Supplier;

import jakarta.persistence.LockModeType;

public interface SupplierRepository extends JpaRepository<Supplier, String>, JpaSpecificationExecutor<Supplier> {

	@Query("select max(s.supplierId) from Supplier s where s.supplierId like concat(:prefix, '%') "
			+ "and length(s.supplierId) = :length")
	String findMaxId(String prefix, int length);

	/** Khoá nhà cung cấp khi ghi công nợ: hai lần thanh toán cùng lúc không trả vượt số nợ. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Supplier s where s.supplierId = :supplierId")
	Optional<Supplier> findForUpdate(String supplierId);
}
