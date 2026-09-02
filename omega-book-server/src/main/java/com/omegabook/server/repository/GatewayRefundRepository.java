package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.GatewayRefund;

import jakarta.persistence.LockModeType;

public interface GatewayRefundRepository extends JpaRepository<GatewayRefund, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select g from GatewayRefund g where g.id = :id")
	Optional<GatewayRefund> findForUpdate(Long id);

	@Query("select g from GatewayRefund g where g.attempt.attemptId = :attemptId order by g.id")
	List<GatewayRefund> findOfAttempt(String attemptId);

	Optional<GatewayRefund> findByReturnOrderId(String returnOrderId);

	@Query("select g from GatewayRefund g where g.returnOrderId in :ids")
	List<GatewayRefund> findOfReturns(Collection<String> ids);

	/** Tổng đã hoàn hoặc đang hoàn (chưa lỗi) của một giao dịch: không hoàn quá số đã nhận. */
	@Query("""
			select coalesce(sum(g.amount), 0) from GatewayRefund g
			where g.attempt.attemptId = :attemptId and g.status <> com.omegabook.common.enums.GatewayRefundStatus.FAILED
			""")
	double committedOf(String attemptId);

	@Query("""
			select g.id from GatewayRefund g
			where g.status = com.omegabook.common.enums.GatewayRefundStatus.PENDING
				and (g.lastCheckedAt is null or g.lastCheckedAt < :checkedBefore)
			order by g.id
			""")
	List<Long> findPendingToCheck(LocalDateTime checkedBefore, Limit limit);
}
