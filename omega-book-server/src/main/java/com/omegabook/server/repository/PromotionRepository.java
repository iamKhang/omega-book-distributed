package com.omegabook.server.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.server.domain.Promotion;

public interface PromotionRepository extends JpaRepository<Promotion, String> {

	/** Khuyến mãi hóa đơn đang có hiệu lực (tính cả ngày bắt đầu và ngày kết thúc) cho các hạng đã cho. */
	@Query("""
			select p from Promotion p
			where p.promotionType = 'PromotionForOrder'
			  and (p.startedDate is null or p.startedDate <= :today)
			  and p.endedDate >= :today
			  and (p.minimumRank is null or p.minimumRank in :ranks)
			order by p.promotionId
			""")
	List<Promotion> findActiveOrderPromotions(LocalDate today, Collection<CustomerRank> ranks);

	@Query("select p from Promotion p where p.promotionId = :promotionId and p.promotionType = 'PromotionForOrder'")
	Optional<Promotion> findOrderPromotion(String promotionId);
}
