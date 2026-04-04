package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Customer;

public interface CustomerRepository extends JpaRepository<Customer, String>, JpaSpecificationExecutor<Customer> {

	Optional<Customer> findFirstByPhoneNumberOrderByCustomerIdAsc(String phoneNumber);

	/** Cộng điểm nguyên tử ở CSDL (không đọc - sửa - ghi nên không mất điểm khi bán song song). */
	@Modifying(flushAutomatically = true)
	@Query("update Customer c set c.score = c.score + :points where c.customerId = :customerId")
	int addPoints(String customerId, int points);

	/** Đọc điểm và khóa dòng khách hàng tới hết transaction (để trừ điểm mà không bị âm). */
	@Query(value = "select score from Customer with (updlock, holdlock) where customerID = :customerId",
			nativeQuery = true)
	Integer lockScore(String customerId);

	/**
	 * Mã các khách hàng đang dùng số điện thoại này, đồng thời GIỮ KHÓA (UPDLOCK, HOLDLOCK) trên khoảng khóa
	 * của số đó trong index IX_Customer_phoneNumber tới hết transaction. Hai máy cùng thêm một số điện thoại
	 * sẽ phải chờ nhau, máy sau thấy bản ghi của máy trước nên không tạo trùng.
	 */
	@Query(value = "select customerID from Customer with (updlock, holdlock) where phoneNumber = :phoneNumber",
			nativeQuery = true)
	List<String> lockIdsByPhoneNumber(String phoneNumber);

	@Query("select max(c.customerId) from Customer c where c.customerId like concat(:prefix, '%') "
			+ "and length(c.customerId) = :length")
	String findMaxId(String prefix, int length);
}
