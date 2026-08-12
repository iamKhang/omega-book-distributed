package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.VoucherCode;

import jakarta.persistence.LockModeType;

/**
 * Mã voucher. Mã luôn tìm theo dạng đã chuẩn hoá ({@code VoucherCodes.normalize}). Sinh, phát hành, huỷ hàng loạt
 * chạy bằng câu SQL trực tiếp trong {@code VoucherCodeService}.
 */
public interface VoucherCodeRepository extends JpaRepository<VoucherCode, Long>, JpaSpecificationExecutor<VoucherCode> {

	@Query("select c from VoucherCode c join fetch c.batch where c.code = :code")
	Optional<VoucherCode> findByCode(String code);

	/** Khoá ghi dòng mã khi thanh toán (kiểm tra lại dưới khoá rồi mới đánh dấu đã dùng). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from VoucherCode c where c.code = :code")
	Optional<VoucherCode> findByCodeForUpdate(String code);

	/** Khoá ghi dòng mã theo codeID (khôi phục mã khi đổi trả). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from VoucherCode c where c.id = :codeId")
	Optional<VoucherCode> findByIdForUpdate(Long codeId);

	/** Đổi trạng thái mã nếu mã đang ở trạng thái {@code from}; trả về số dòng bị đổi. */
	@Modifying(flushAutomatically = true)
	@Query("update VoucherCode c set c.state = :to where c.id = :codeId and c.state = :from")
	int changeState(Long codeId, VoucherCode.State from, VoucherCode.State to);

	/**
	 * Đánh dấu đã dùng khi thanh toán: phải ảnh hưởng đúng 1 dòng (mã đang ở trạng thái đã phát hành). Câu UPDATE
	 * trực tiếp, không qua entity: gọi sau khi đã khoá dòng mã ({@link #findByCodeForUpdate}).
	 */
	default int markUsed(Long codeId) {
		return changeState(codeId, VoucherCode.State.ISSUED, VoucherCode.State.USED);
	}

	/** Khôi phục mã đã dùng về đã phát hành (khách trả toàn bộ hoá đơn): phải ảnh hưởng đúng 1 dòng. */
	default int markRestored(Long codeId) {
		return changeState(codeId, VoucherCode.State.USED, VoucherCode.State.ISSUED);
	}

	long countByBatch_BatchId(String batchId);

	/** Các mã (đã chuẩn hoá) trong danh sách đã có trong CSDL, ở bất kì đợt nào. */
	@Query("select c.code from VoucherCode c where c.code in :codes")
	List<String> findExistingCodes(Collection<String> codes);

	/** Mã của một đợt theo mã chuẩn hoá: [codeID, code]. */
	@Query("select c.id, c.code from VoucherCode c where c.batch.batchId = :batchId and c.code in :codes")
	List<Object[]> findIdsInBatch(String batchId, Collection<String> codes);

	/** Các mã thuộc đợt trong danh sách codeID. */
	@Query("select c.id from VoucherCode c where c.batch.batchId = :batchId and c.id in :codeIds")
	List<Long> findExistingIdsInBatch(String batchId, Collection<Long> codeIds);

	/** Số mã của đợt có codeID trong khoảng (tính cả hai đầu). */
	@Query("select count(c) from VoucherCode c where c.batch.batchId = :batchId and c.id between :fromId and :toId")
	long countInRange(String batchId, Long fromId, Long toId);

	/** Danh sách mã có phân trang: nạp sẵn khách, người phát hành, người huỷ (tránh truy vấn từng dòng). */
	@Override
	@EntityGraph(attributePaths = { "customer", "issuedBy", "cancelledBy" })
	Page<VoucherCode> findAll(Specification<VoucherCode> spec, Pageable pageable);

	@Query("select c from VoucherCode c left join fetch c.customer left join fetch c.issuedBy "
			+ "left join fetch c.cancelledBy where c.id in :codeIds order by c.id")
	List<VoucherCode> findWithCustomer(Collection<Long> codeIds);

	@Query("select c from VoucherCode c left join fetch c.customer left join fetch c.issuedBy "
			+ "left join fetch c.cancelledBy where c.batch.batchId = :batchId order by c.id")
	List<VoucherCode> findAllOfBatch(String batchId);

	/**
	 * Số mã theo trạng thái của các đợt: [batchID, tổng, chưa phát hành, đã phát hành còn hạn, đã dùng, hết hạn
	 * chưa dùng, đã huỷ].
	 */
	@Query(nativeQuery = true, value = """
			SELECT batchID, count(*),
			       count(*) FILTER (WHERE status = 'NEW'),
			       count(*) FILTER (WHERE status = 'ISSUED' AND validTo >= :today),
			       count(*) FILTER (WHERE status = 'USED'),
			       count(*) FILTER (WHERE status = 'ISSUED' AND validTo < :today),
			       count(*) FILTER (WHERE status = 'CANCELLED')
			FROM VoucherCode
			WHERE batchID IN (:batchIds)
			GROUP BY batchID
			""")
	List<Object[]> countByStatus(Collection<String> batchIds, java.time.LocalDate today);

	/** Đợt đã có mã nào chưa (không đổi được tiền tố khi đã có mã). */
	boolean existsByBatch_BatchId(String batchId);

	@Modifying
	@Query("delete from VoucherCode c where c.batch.batchId = :batchId")
	int deleteByBatch(String batchId);
}
