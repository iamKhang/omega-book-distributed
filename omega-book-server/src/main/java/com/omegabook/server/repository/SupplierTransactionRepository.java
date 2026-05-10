package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.SupplierTransaction;

public interface SupplierTransactionRepository extends JpaRepository<SupplierTransaction, Long> {

	@Query("select coalesce(sum(t.amount), 0) from SupplierTransaction t where t.supplier.supplierId = :supplierId")
	double balance(String supplierId);

	/** Sổ công nợ của một nhà cung cấp theo thứ tự phát sinh. */
	@Query("""
			select t from SupplierTransaction t left join fetch t.employee
			where t.supplier.supplierId = :supplierId order by t.createdAt, t.id
			""")
	List<SupplierTransaction> findLedger(String supplierId);

	@Query(value = """
			select t from SupplierTransaction t left join fetch t.employee
			where t.supplier.supplierId = :supplierId
			""", countQuery = "select count(t) from SupplierTransaction t where t.supplier.supplierId = :supplierId")
	Page<SupplierTransaction> findPage(String supplierId, Pageable pageable);

	/** Mọi phát sinh, để tính công nợ và phần quá hạn của từng nhà cung cấp. */
	@Query("select t from SupplierTransaction t join fetch t.supplier order by t.createdAt, t.id")
	List<SupplierTransaction> findAllForBalances();
}
