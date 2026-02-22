package com.omegabook.server.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.ProductPromotionDetail;

public interface ProductPromotionDetailRepository
		extends JpaRepository<ProductPromotionDetail, ProductPromotionDetail.Id> {

	/** Khuyến mãi sản phẩm đang có hiệu lực (tính cả ngày bắt đầu và ngày kết thúc). */
	@Query("""
			select d from ProductPromotionDetail d join fetch d.promotion p
			where d.id.productId in :productIds
			  and p.promotionType = 'PromotionForProduct'
			  and (p.startedDate is null or p.startedDate <= :today)
			  and p.endedDate >= :today
			""")
	List<ProductPromotionDetail> findActiveForProducts(Collection<String> productIds, LocalDate today);
}
