package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.server.common.IdPrefixes;
import com.omegabook.server.domain.ReturnOrder;

import jakarta.persistence.LockModeType;

public interface ReturnOrderRepository extends JpaRepository<ReturnOrder, String>, JpaSpecificationExecutor<ReturnOrder> {

	/** Mã lớn nhất trước tiên; xem {@link IdPrefixes} (chỉ mục text_pattern_ops ở V9). */
	default List<String> findIdsWithPrefix(String prefix, Limit limit) {
		return findIdsInRange(prefix, IdPrefixes.upperBound(prefix), limit.max());
	}

	@Query(value = "select returnOrderID from ReturnOrder where returnOrderID ~>=~ :prefix and returnOrderID ~<~ :upper "
			+ "order by returnOrderID using ~>~ limit :limit", nativeQuery = true)
	List<String> findIdsInRange(String prefix, String upper, int limit);

	/**
	 * Khóa đơn đổi trả tới hết transaction ({@code SELECT ... FOR UPDATE}). Hai người cùng duyệt
	 * một đơn thì người sau phải chờ và thấy trạng thái mới, nên kho không bị cập nhật hai lần.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from ReturnOrder r where r.returnOrderId = :returnOrderId")
	Optional<ReturnOrder> findForUpdate(String returnOrderId);

	@Query("""
			select r from ReturnOrder r
			join fetch r.bill b
			join fetch b.customer
			left join fetch r.employee
			left join fetch r.decidedBy
			left join fetch r.refundedBy
			where r.returnOrderId = :returnOrderId
			""")
	Optional<ReturnOrder> findForView(String returnOrderId);

	/** Số lượng đã đổi trả của từng sản phẩm trong hóa đơn: [productId, tổng số lượng]. */
	@Query("""
			select d.id.productId, sum(d.quantity) from ReturnOrderDetail d
			where d.returnOrder.bill.orderId = :orderId and d.returnOrder.status in :statuses
			group by d.id.productId
			""")
	List<Object[]> sumReturnedQuantities(String orderId, Collection<ReturnStatus> statuses);

	/**
	 * Số lượng đã trả của từng sản phẩm trong hoá đơn, chỉ tính các đơn ở trạng thái {@code status} và đúng loại
	 * ({@code refundType = true}: trả hàng hoàn tiền): [productId, tổng số lượng].
	 */
	@Query("""
			select d.id.productId, sum(d.quantity) from ReturnOrderDetail d
			where d.returnOrder.bill.orderId = :orderId and d.returnOrder.status = :status
				and d.returnOrder.refundType = :refundType
			group by d.id.productId
			""")
	List<Object[]> sumReturnedQuantitiesOfType(String orderId, ReturnStatus status, boolean refundType);

	/** Số đơn đổi trả của mỗi hóa đơn: [orderId, số đơn]. */
	@Query("""
			select r.bill.orderId, count(r) from ReturnOrder r
			where r.bill.orderId in :orderIds and r.status in :statuses
			group by r.bill.orderId
			""")
	List<Object[]> countByBills(Collection<String> orderIds, Collection<ReturnStatus> statuses);
}
