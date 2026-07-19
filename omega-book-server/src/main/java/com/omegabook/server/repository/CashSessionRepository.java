package com.omegabook.server.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.CashSession;

import jakarta.persistence.LockModeType;

public interface CashSessionRepository extends JpaRepository<CashSession, String>,
		JpaSpecificationExecutor<CashSession> {

	@Query("""
			select s from CashSession s
			join fetch s.store
			join fetch s.register
			join fetch s.openedBy
			where s.register.registerId = :registerId and s.status = com.omegabook.common.enums.CashSessionStatus.OPEN
			""")
	Optional<CashSession> findOpenAt(String registerId);

	@Query("""
			select s from CashSession s
			join fetch s.register
			join fetch s.openedBy
			where s.store.storeId = :storeId and s.status = com.omegabook.common.enums.CashSessionStatus.OPEN
			order by s.register.registerId
			""")
	List<CashSession> findOpenInStore(String storeId);

	@Query("""
			select s from CashSession s
			where s.register.registerId = :registerId and s.status = com.omegabook.common.enums.CashSessionStatus.CLOSED
			order by s.closedAt desc
			""")
	List<CashSession> findLastClosedAt(String registerId, Limit limit);

	@Query("""
			select s from CashSession s
			join fetch s.register
			join fetch s.openedBy
			left join fetch s.closedBy
			where s.store.storeId = :storeId and s.businessDate = :businessDate
			order by s.openedAt
			""")
	List<CashSession> findOfDay(String storeId, LocalDate businessDate);

	@Query("""
			select s from CashSession s
			join fetch s.store
			join fetch s.register
			join fetch s.openedBy
			where s.sessionId = :sessionId
			""")
	Optional<CashSession> findDetailed(String sessionId);

	/**
	 * Khoá ca tới hết transaction. Thanh toán vào ca, nộp tiền, kết ca đều khoá ca trước, nên kết ca chờ các thanh toán
	 * đang chạy xong và tiền phải có tính đủ mọi hoá đơn; thanh toán sau đó thấy ca đã kết.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from CashSession s where s.sessionId = :sessionId")
	Optional<CashSession> findForUpdate(String sessionId);

	/** Mã ca đang mở của quầy (chỉ lấy mã để sau đó khoá và đọc lại ca). */
	@Query("""
			select s.sessionId from CashSession s
			where s.register.registerId = :registerId and s.status = com.omegabook.common.enums.CashSessionStatus.OPEN
			""")
	Optional<String> findOpenIdAt(String registerId);

	@Query("""
			select s.sessionId from CashSession s
			where s.store.storeId = :storeId and s.status = com.omegabook.common.enums.CashSessionStatus.OPEN
			""")
	List<String> findOpenIdsInStore(String storeId);

	@Query("""
			select count(s) from CashSession s
			where s.store.storeId = :storeId and s.businessDate = :businessDate
			  and s.status = com.omegabook.common.enums.CashSessionStatus.OPEN
			""")
	long countOpenOfDay(String storeId, LocalDate businessDate);
}
