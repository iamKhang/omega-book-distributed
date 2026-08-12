package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.VoucherRedemption;

public interface VoucherRedemptionRepository extends JpaRepository<VoucherRedemption, Long> {

	/** Lần dùng còn hiệu lực của mã (chưa bị huỷ do khôi phục mã). */
	@Query("select r from VoucherRedemption r join fetch r.bill left join fetch r.store "
			+ "where r.code.id = :codeId and r.reversedAt is null")
	Optional<VoucherRedemption> findActive(Long codeId);

	@Query("select r from VoucherRedemption r join fetch r.bill left join fetch r.store "
			+ "where r.code.id in :codeIds and r.reversedAt is null")
	List<VoucherRedemption> findActive(Collection<Long> codeIds);

	/** Các lần dùng còn hiệu lực của mọi mã trong đợt (xuất danh sách mã). */
	@Query("select r from VoucherRedemption r join fetch r.bill left join fetch r.store "
			+ "where r.code.batch.batchId = :batchId and r.reversedAt is null")
	List<VoucherRedemption> findActiveOfBatch(String batchId);

	/** Mọi lần dùng của mã, cũ trước. */
	@Query("select r from VoucherRedemption r join fetch r.bill left join fetch r.store join fetch r.employee "
			+ "where r.code.id = :codeId order by r.usedAt, r.id")
	List<VoucherRedemption> findHistory(Long codeId);

	/** Lần dùng của hoá đơn (mỗi hoá đơn tối đa một mã). */
	@Query("select r from VoucherRedemption r join fetch r.code where r.bill.orderId = :orderId")
	Optional<VoucherRedemption> findByOrderId(String orderId);
}
