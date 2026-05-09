package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.StockLevel;

public interface StockLevelRepository extends JpaRepository<StockLevel, StockLevel.Key>,
		JpaSpecificationExecutor<StockLevel> {

	@Query("select l from StockLevel l where l.key.storeId = :storeId and l.key.productId in :productIds")
	List<StockLevel> findByStore(String storeId, Collection<String> productIds);

	@Query("select l from StockLevel l where l.key.productId = :productId order by l.key.storeId")
	List<StockLevel> findByProduct(String productId);

	/** Tổng số đang có ở mọi cửa hàng (bán được + hàng lỗi). */
	@Query("select coalesce(sum(l.onHand + l.damaged), 0) from StockLevel l where l.key.productId = :productId")
	long ownedQuantity(String productId);
}
