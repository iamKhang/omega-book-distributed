package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.server.domain.PurchaseOrder;

import jakarta.persistence.LockModeType;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, String>,
		JpaSpecificationExecutor<PurchaseOrder> {

	/** Khoá đơn tới hết transaction: hai phiếu nhập cùng lúc không nhận vượt số đặt. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from PurchaseOrder p where p.purchaseOrderId = :purchaseOrderId")
	Optional<PurchaseOrder> findForUpdate(String purchaseOrderId);

	/** Số đang đặt chưa về của từng sản phẩm tại một cửa hàng: [productId, số lượng]. */
	@Query("""
			select d.id.productId, sum(d.quantity - d.receivedQuantity) from PurchaseOrderDetail d
			where d.purchaseOrder.store.storeId = :storeId and d.purchaseOrder.status in :statuses
				and d.quantity > d.receivedQuantity
			group by d.id.productId
			""")
	List<Object[]> onOrder(String storeId, Collection<PurchaseOrderStatus> statuses);
}
