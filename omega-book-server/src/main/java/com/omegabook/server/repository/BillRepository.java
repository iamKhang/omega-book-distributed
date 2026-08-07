package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.common.IdPrefixes;
import com.omegabook.server.domain.Bill;

import jakarta.persistence.LockModeType;

public interface BillRepository extends JpaRepository<Bill, String>, JpaSpecificationExecutor<Bill> {

	/** Mã lớn nhất trước tiên; xem {@link IdPrefixes} (chỉ mục text_pattern_ops ở V9). */
	default List<String> findIdsWithPrefix(String prefix, Limit limit) {
		return findIdsInRange(prefix, IdPrefixes.upperBound(prefix), limit.max());
	}

	@Query(value = "select orderID from Bill where orderID ~>=~ :prefix and orderID ~<~ :upper "
			+ "order by orderID using ~>~ limit :limit", nativeQuery = true)
	List<String> findIdsInRange(String prefix, String upper, int limit);

	@Query("select count(b) from Bill b where b.paid = false and b.employee.employeeId = :employeeId")
	long countDraftsOf(String employeeId);

	/** Đơn tạm của các nhân viên cùng cửa hàng (nhân viên chưa gán cửa hàng thì xem đơn của nhau). */
	@Query("""
			select distinct b from Bill b
			join fetch b.customer
			join fetch b.employee e
			left join e.store s
			left join fetch b.details
			where b.paid = false
			  and ((:storeId is null and s is null) or s.storeId = :storeId)
			order by b.orderAt desc
			""")
	List<Bill> findDraftsInStore(String storeId);

	@Query("""
			select b from Bill b
			join fetch b.customer
			join fetch b.employee e
			left join fetch e.store
			where b.orderId = :orderId and b.paid = false
			""")
	Optional<Bill> findDraft(String orderId);

	@Query("select b from Bill b where b.paid = false and b.employee.employeeId = :employeeId")
	List<Bill> findDraftsOf(String employeeId);

	@Query("select b from Bill b where b.paid = false and b.orderAt < :before")
	List<Bill> findDraftsCreatedBefore(LocalDateTime before);

	/** Hóa đơn đã thanh toán kèm khách hàng, nhân viên, cửa hàng, khuyến mãi (để xem/in). */
	@Query("""
			select b from Bill b
			join fetch b.customer
			join fetch b.employee e
			left join fetch e.store
			left join fetch b.promotion
			where b.orderId = :orderId and b.paid = true
			""")
	Optional<Bill> findPaid(String orderId);

	/**
	 * Khóa hóa đơn đã thanh toán tới hết transaction. Hai đơn đổi trả lập cùng lúc cho một hóa đơn phải
	 * chờ nhau, nên tổng số lượng đổi trả không vượt số lượng đã mua.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Bill b where b.orderId = :orderId and b.paid = true")
	Optional<Bill> findPaidForUpdate(String orderId);
}
