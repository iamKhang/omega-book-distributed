package com.omegabook.server.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.PromotionKind;
import com.omegabook.server.domain.Promotion;

import jakarta.persistence.LockModeType;

public interface PromotionRepository extends JpaRepository<Promotion, String>, JpaSpecificationExecutor<Promotion> {

	/**
	 * Khuyến mãi hoá đơn đang diễn ra tại cửa hàng (đã kích hoạt, chưa dừng, tính cả ngày bắt đầu và kết thúc).
	 * Điều kiện khách hàng, giá trị đơn tối thiểu do {@code PricingService} xét.
	 */
	@Query("""
			select p from Promotion p
			where p.kind = :kind and p.state = :active
			  and (p.startedDate is null or p.startedDate <= :today)
			  and p.endedDate >= :today
			  and (p.allStores = true
			       or exists (select 1 from Promotion px join px.stores s where px = p and s.storeId = :storeId))
			order by p.promotionId
			""")
	List<Promotion> findRunning(PromotionKind kind, Promotion.State active, LocalDate today, String storeId);

	default List<Promotion> findRunning(PromotionKind kind, LocalDate today, String storeId) {
		return findRunning(kind, Promotion.State.ACTIVE, today, storeId);
	}

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Promotion p where p.promotionId = :promotionId")
	Optional<Promotion> findForUpdate(String promotionId);
}
