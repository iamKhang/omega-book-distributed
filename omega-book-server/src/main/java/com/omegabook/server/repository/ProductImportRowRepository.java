package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.server.domain.ProductImportRow;

public interface ProductImportRowRepository extends JpaRepository<ProductImportRow, ProductImportRow.Key> {

	/** Các dòng của một lần nhập: sheet sách trước, rồi theo số dòng. */
	@Query("select r from ProductImportRow r where r.key.importId = :importId "
			+ "order by case when r.kind = com.omegabook.common.enums.ProductKind.BOOK then 0 else 1 end, "
			+ "r.key.sheet, r.key.rowNumber")
	List<ProductImportRow> findByImport(String importId);

	@Query("select r from ProductImportRow r where r.key.importId = :importId and r.outcome = :outcome "
			+ "order by case when r.kind = com.omegabook.common.enums.ProductKind.BOOK then 0 else 1 end, "
			+ "r.key.sheet, r.key.rowNumber")
	List<ProductImportRow> findByImportAndOutcome(String importId, ProductImportOutcome outcome);

	@Query("select r from ProductImportRow r where r.key.importId = :importId and r.key.sheet = :sheet "
			+ "and r.key.rowNumber = :rowNumber")
	Optional<ProductImportRow> findRow(String importId, String sheet, int rowNumber);

	@Query("select count(r) from ProductImportRow r where r.key.importId = :importId and r.outcome = :outcome")
	long countByOutcome(String importId, ProductImportOutcome outcome);
}
