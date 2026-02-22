package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Bill;

public interface BillRepository extends JpaRepository<Bill, String> {

	@Query("select b.orderId from Bill b where b.orderId like concat(:prefix, '%') order by b.orderId desc")
	List<String> findIdsWithPrefix(String prefix, Limit limit);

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
}
