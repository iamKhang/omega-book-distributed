package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.StockBucket;
import com.omegabook.server.domain.StockMovement;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long>,
		JpaSpecificationExecutor<StockMovement> {

	/** Nhập - xuất - tồn theo sản phẩm: [productId, tồn đầu kỳ, tổng nhập, tổng xuất]. */
	@Query("""
			select m.product.productId,
				sum(case when m.createdAt < :from then m.quantity else 0 end),
				sum(case when m.createdAt >= :from and m.quantity > 0 then m.quantity else 0 end),
				sum(case when m.createdAt >= :from and m.quantity < 0 then -m.quantity else 0 end)
			from StockMovement m
			where m.storeId = :storeId and m.bucket = :bucket and m.createdAt < :to
			group by m.product.productId
			order by m.product.productId
			""")
	List<Object[]> summarize(String storeId, StockBucket bucket, LocalDateTime from, LocalDateTime to);

	List<StockMovement> findByReferenceIdOrderByIdAsc(String referenceId);
}
