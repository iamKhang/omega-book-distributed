package com.omegabook.server.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.PromotionKind;
import com.omegabook.server.domain.ProductPromotionDetail;
import com.omegabook.server.domain.Promotion;

public interface ProductPromotionDetailRepository
		extends JpaRepository<ProductPromotionDetail, ProductPromotionDetail.Id> {

	/** Khuyến mãi sản phẩm đang diễn ra tại cửa hàng (tính cả ngày bắt đầu và ngày kết thúc). */
	@Query("""
			select d from ProductPromotionDetail d join fetch d.promotion p
			where d.id.productId in :productIds
			  and p.kind = :kind
			  and p.state = :active
			  and (p.startedDate is null or p.startedDate <= :today)
			  and p.endedDate >= :today
			  and (p.allStores = true
			       or exists (select 1 from Promotion px join px.stores s where px = p and s.storeId = :storeId))
			""")
	List<ProductPromotionDetail> findRunningForProducts(Collection<String> productIds, PromotionKind kind,
			Promotion.State active, LocalDate today, String storeId);

	default List<ProductPromotionDetail> findRunningForProducts(Collection<String> productIds, LocalDate today,
			String storeId) {
		return findRunningForProducts(productIds, PromotionKind.PRODUCT, Promotion.State.ACTIVE, today, storeId);
	}

	/**
	 * Chương trình sản phẩm khác (đã kích hoạt, chưa dừng, chưa kết thúc) có cùng sản phẩm và giao thời gian với
	 * [{@code from}, {@code to}]; dùng để cảnh báo trùng chương trình.
	 */
	@Query("""
			select d from ProductPromotionDetail d join fetch d.promotion p
			where d.id.productId in :productIds and p.promotionId <> :promotionId
			  and p.kind = :kind
			  and p.state = :active
			  and p.endedDate >= :today
			  and (p.startedDate is null or p.startedDate <= :to) and p.endedDate >= :from
			order by p.promotionId
			""")
	List<ProductPromotionDetail> findOverlapping(Collection<String> productIds, String promotionId,
			PromotionKind kind, Promotion.State active, LocalDate from, LocalDate to, LocalDate today);

	default List<ProductPromotionDetail> findOverlapping(Collection<String> productIds, String promotionId,
			LocalDate from, LocalDate to, LocalDate today) {
		return findOverlapping(productIds, promotionId, PromotionKind.PRODUCT, Promotion.State.ACTIVE, from, to,
				today);
	}

	/** Số sản phẩm của từng chương trình: mỗi phần tử là {mã chương trình, số sản phẩm}. */
	@Query("""
			select d.id.promotionId, count(d) from ProductPromotionDetail d
			where d.id.promotionId in :promotionIds
			group by d.id.promotionId
			""")
	List<Object[]> countByPromotion(Collection<String> promotionIds);
}
