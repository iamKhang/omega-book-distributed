package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.GoodsReceipt;

public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, String>,
		JpaSpecificationExecutor<GoodsReceipt> {

	@Query("""
			select r from GoodsReceipt r left join fetch r.employee
			where r.purchaseOrder.purchaseOrderId = :purchaseOrderId order by r.receivedAt
			""")
	List<GoodsReceipt> findByPurchaseOrder(String purchaseOrderId);

	/** Giá nhập của các lần nhận gần nhất một sản phẩm từ một nhà cung cấp (mới nhất trước). */
	@Query("""
			select d.unitCost from GoodsReceiptDetail d
			where d.receipt.supplier.supplierId = :supplierId and d.id.productId = :productId
				and d.acceptedQuantity > 0
			order by d.receipt.receivedAt desc
			""")
	List<Double> lastUnitCosts(String supplierId, String productId, Limit limit);
}
