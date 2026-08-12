package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.server.domain.VoucherFailedAttempt;

public interface VoucherFailedAttemptRepository extends JpaRepository<VoucherFailedAttempt, Long> {

	/** Các lần nhập sai chưa được mở khoá của nhân viên từ thời điểm {@code since}, mới nhất trước. */
	@Query("select a from VoucherFailedAttempt a where a.employeeId = :employeeId and a.cleared = false "
			+ "and a.attemptedAt >= :since order by a.attemptedAt desc, a.id desc")
	List<VoucherFailedAttempt> findRecent(String employeeId, LocalDateTime since);

	/**
	 * Khoá tư vấn (advisory lock) độc quyền theo băm 64 bit của {@code key}, giữ tới hết transaction (phải gọi trong
	 * transaction). Dùng để xếp hàng các lần nhập voucher của cùng một nhân viên.
	 *
	 * @return luôn là 1
	 */
	@Query(value = "select count(*) from pg_advisory_xact_lock(hashtextextended(:key, 0))", nativeQuery = true)
	long lockAdvisory(String key);

	/** Đổi lí do của một lần nhập đã giữ chỗ. */
	@Modifying
	@Query("update VoucherFailedAttempt a set a.reason = :reason where a.id = :id")
	int updateReason(Long id, VoucherRejectReason reason);

	/** Các lần nhập sai chưa được mở khoá của mọi nhân viên từ thời điểm {@code since}. */
	@Query("select a from VoucherFailedAttempt a where a.cleared = false and a.attemptedAt >= :since "
			+ "order by a.employeeId, a.attemptedAt desc, a.id desc")
	List<VoucherFailedAttempt> findAllRecent(LocalDateTime since);

	/** Các cửa hàng nơi nhân viên có lần nhập sai chưa được mở khoá. */
	@Query("select distinct a.storeId from VoucherFailedAttempt a where a.employeeId = :employeeId "
			+ "and a.cleared = false and a.storeId is not null")
	List<String> findUnclearedStores(String employeeId);

	/** Mở khoá: mọi lần nhập sai chưa mở khoá của nhân viên không còn được đếm. */
	@Modifying
	@Query("update VoucherFailedAttempt a set a.cleared = true, a.clearedAt = :now, a.clearedBy = :clearedBy "
			+ "where a.employeeId = :employeeId and a.cleared = false")
	int clear(String employeeId, String clearedBy, LocalDateTime now);
}
