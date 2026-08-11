package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.server.domain.ProductImport;

public interface ProductImportRepository extends JpaRepository<ProductImport, String> {

	/**
	 * Nhận quyền ghi một lần nhập: chỉ một yêu cầu đổi được trạng thái từ VALIDATED sang COMMITTED (hai máy bấm ghi
	 * cùng lúc thì máy sau nhận 0 dòng).
	 *
	 * @return 1 nếu nhận được, 0 nếu lần nhập không còn ở trạng thái chờ ghi hoặc đã quá hạn
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update ProductImport i set i.status = com.omegabook.common.enums.ProductImportStatus.COMMITTED, "
			+ "i.committedAt = :now where i.importId = :importId "
			+ "and i.status = com.omegabook.common.enums.ProductImportStatus.VALIDATED and i.uploadedAt > :notBefore")
	int claimForCommit(String importId, LocalDateTime now, LocalDateTime notBefore);

	/**
	 * Đổi trạng thái nếu lần nhập đang ở trạng thái {@code from} (huỷ, hết hạn); hai yêu cầu cùng lúc thì chỉ một bên
	 * đổi được.
	 *
	 * @return 1 nếu đã đổi, 0 nếu trạng thái đã khác
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update ProductImport i set i.status = :to where i.importId = :importId and i.status = :from")
	int changeStatus(String importId, ProductImportStatus from, ProductImportStatus to);

	List<ProductImport> findByStatusAndUploadedAtBefore(ProductImportStatus status, LocalDateTime before);

	/** Lần nhập đã ghi gần nhất của cùng một file (theo SHA-256), khác lần nhập {@code importId}. */
	Optional<ProductImport> findFirstBySha256AndStatusAndImportIdNotOrderByCommittedAtDesc(String sha256,
			ProductImportStatus status, String importId);

	/** Lần nhập đã ghi trước thời điểm cho trước mà vẫn còn dòng chưa xử lý (máy chủ dừng giữa lúc ghi). */
	@Query("select i from ProductImport i where i.status = com.omegabook.common.enums.ProductImportStatus.COMMITTED "
			+ "and i.committedAt < :before and exists (select 1 from ProductImportRow r where r.key.importId = "
			+ "i.importId and r.outcome = com.omegabook.common.enums.ProductImportOutcome.CREATE)")
	List<ProductImport> findInterruptedCommits(LocalDateTime before);
}
