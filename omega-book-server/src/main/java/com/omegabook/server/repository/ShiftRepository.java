package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.common.IdPrefixes;
import com.omegabook.server.domain.Shift;

import jakarta.persistence.LockModeType;

public interface ShiftRepository extends JpaRepository<Shift, String>, JpaSpecificationExecutor<Shift> {

	List<Shift> findByAccountIdAndEndedAtIsNull(String accountId);

	boolean existsByShiftIdAndAccountIdAndEndedAtIsNull(String shiftId, String accountId);

	/** Mã lớn nhất trước tiên; xem {@link IdPrefixes} (chỉ mục text_pattern_ops ở V9). */
	default List<String> findIdsWithPrefix(String prefix, Limit limit) {
		return findIdsInRange(prefix, IdPrefixes.upperBound(prefix), limit.max());
	}

	@Query(value = "select shiftID from Shift where shiftID ~>=~ :prefix and shiftID ~<~ :upper "
			+ "order by shiftID using ~>~ limit :limit", nativeQuery = true)
	List<String> findIdsInRange(String prefix, String upper, int limit);

	/**
	 * Phiên đang mở bắt đầu sau {@code since} (token còn hạn), gom theo ứng dụng, nền tảng, phiên bản máy quầy: mỗi dòng
	 * là {@code [clientApp, clientPlatform, clientVersion, số phiên, lần đăng nhập gần nhất]}.
	 */
	@Query("select s.clientApp, s.clientPlatform, s.clientVersion, count(s), max(s.startedAt) from Shift s "
			+ "where s.endedAt is null and s.startedAt >= :since "
			+ "group by s.clientApp, s.clientPlatform, s.clientVersion")
	List<Object[]> countOpenByClient(java.time.LocalDateTime since);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Shift s where s.shiftId = :shiftId")
	Optional<Shift> findForUpdate(String shiftId);
}
