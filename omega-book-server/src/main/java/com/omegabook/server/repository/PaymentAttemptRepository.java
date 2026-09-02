package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.server.domain.PaymentAttempt;

import jakarta.persistence.LockModeType;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, String>,
		JpaSpecificationExecutor<PaymentAttempt> {

	/** Khoá dòng: mọi thay đổi trạng thái (nhận tiền, huỷ, hết hạn, xác nhận tay) đi qua khoá này. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from PaymentAttempt a where a.attemptId = :attemptId")
	Optional<PaymentAttempt> findForUpdate(String attemptId);

	@Query("select a.attemptId from PaymentAttempt a where a.provider = :provider and a.providerOrderId = :orderId")
	Optional<String> findIdByProviderOrder(PaymentProvider provider, String orderId);

	@Query("""
			select a.attemptId from PaymentAttempt a
			where a.register.registerId = :registerId and a.status = com.omegabook.common.enums.PaymentAttemptStatus.PENDING
			""")
	List<String> findPendingIdsAtRegister(String registerId);

	@Query("""
			select a.attemptId from PaymentAttempt a
			where a.draftId = :draftId and a.status = com.omegabook.common.enums.PaymentAttemptStatus.PENDING
			""")
	List<String> findPendingIdsOfDraft(String draftId);

	/** Mã còn chờ và chưa quá hạn (cộng thời gian chờ) của ca: chặn kết ca. */
	@Query("""
			select a.attemptId from PaymentAttempt a
			where a.cashSession.sessionId = :sessionId and a.status = com.omegabook.common.enums.PaymentAttemptStatus.PENDING
				and a.expiresAt > :after
			""")
	List<String> findLivePendingOfSession(String sessionId, LocalDateTime after);

	/** Mã còn chờ để server hỏi cổng (cũ nhất trước). */
	@Query("""
			select a.attemptId from PaymentAttempt a
			where a.status = com.omegabook.common.enums.PaymentAttemptStatus.PENDING
				and (a.lastCheckedAt is null or a.lastCheckedAt < :checkedBefore)
			order by a.createdAt
			""")
	List<String> findPendingToCheck(LocalDateTime checkedBefore, Limit limit);

	/** Mã đã huỷ, hết hạn gần đây: hỏi lại cổng để bắt tiền tới muộn khi cổng không gọi về được. */
	@Query("""
			select a.attemptId from PaymentAttempt a
			where a.status in (com.omegabook.common.enums.PaymentAttemptStatus.CANCELLED,
					com.omegabook.common.enums.PaymentAttemptStatus.EXPIRED)
				and a.closedAt > :closedAfter and (a.lastCheckedAt is null or a.lastCheckedAt < :checkedBefore)
			order by a.closedAt
			""")
	List<String> findRecentlyClosedToCheck(LocalDateTime closedAfter, LocalDateTime checkedBefore, Limit limit);

	/** Đã nhận tiền nhưng chưa có hoá đơn và chưa ghi vấn đề (server dừng giữa chừng): làm tiếp. */
	@Query("""
			select a.attemptId from PaymentAttempt a
			where a.status = com.omegabook.common.enums.PaymentAttemptStatus.PAID and a.orderId is null
				and (a.issue is null or a.issue = com.omegabook.common.enums.PaymentIssue.MANUAL_CONFIRMED)
			""")
	List<String> findPaidWithoutBill(Limit limit);

	Optional<PaymentAttempt> findByOrderId(String orderId);

	/** Đã xác nhận tay mà cổng chưa xác nhận: tác vụ nền hỏi cổng. */
	@Query("""
			select a.attemptId from PaymentAttempt a
			where a.status = com.omegabook.common.enums.PaymentAttemptStatus.PAID and a.manualConfirmedAt is not null
				and a.providerTransactionId is null and a.manualConfirmedAt > :after
				and (a.lastCheckedAt is null or a.lastCheckedAt < :checkedBefore)
			""")
	List<String> findManualUnconfirmed(LocalDateTime after, LocalDateTime checkedBefore, Limit limit);
}
