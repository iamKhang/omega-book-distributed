package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.common.IdPrefixes;
import com.omegabook.server.domain.Customer;

public interface CustomerRepository extends JpaRepository<Customer, String>, JpaSpecificationExecutor<Customer> {

	Optional<Customer> findFirstByPhoneNumberOrderByCustomerIdAsc(String phoneNumber);

	/** Cộng điểm nguyên tử ở CSDL (không đọc - sửa - ghi nên không mất điểm khi bán song song). */
	@Modifying(flushAutomatically = true)
	@Query("update Customer c set c.score = c.score + :points where c.customerId = :customerId")
	int addPoints(String customerId, int points);

	/**
	 * Đọc điểm và khóa dòng khách hàng tới hết transaction (để trừ điểm mà không bị âm).
	 * <p>
	 * Dùng {@code FOR NO KEY UPDATE} (giống PESSIMISTIC_WRITE của Hibernate), KHÔNG dùng {@code FOR UPDATE}: khoá
	 * này vẫn loại trừ nhau giữa các lần trừ/cộng điểm (UPDATE cột không phải khoá cũng lấy NO KEY UPDATE) nhưng không
	 * chặn kiểm tra khoá ngoại (FOR KEY SHARE) khi máy khác chèn Bill, ReturnOrder cho cùng khách. {@code FOR UPDATE}
	 * chặn cả kiểm tra đó, gây deadlock giữa thanh toán (chèn Bill rồi khoá Product) và duyệt đổi trả (khoá Product
	 * rồi khoá điểm) mà SQL Server cũ (UPDLOCK, HOLDLOCK) không có.
	 */
	@Query(value = "select score from Customer where customerID = :customerId for no key update", nativeQuery = true)
	Integer lockScore(String customerId);

	/** Tiền tố khoá tư vấn của số điện thoại (tách khỏi các khoá tư vấn khác nếu sau này có thêm). */
	String PHONE_LOCK_PREFIX = "Customer.phoneNumber:";

	/**
	 * Mã các khách hàng đang dùng số điện thoại này, sau khi GIỮ KHOÁ trên chính số đó tới hết transaction. Hai máy
	 * cùng thêm (hoặc đổi sang) một số điện thoại sẽ phải chờ nhau, máy sau đọc lại sau khi máy trước commit nên thấy
	 * bản ghi của máy trước và không tạo trùng.
	 * <p>
	 * SQL Server cũ dùng khoá khoảng (UPDLOCK, HOLDLOCK) trên index nên khoá được cả số CHƯA có dòng nào. PostgreSQL
	 * không có khoá khoảng ở READ COMMITTED (SELECT ... FOR UPDATE chỉ khoá dòng đang có), nên dùng khoá tư vấn
	 * {@code pg_advisory_xact_lock} theo băm của số điện thoại; khoá tự nhả khi transaction kết thúc.
	 */
	default List<String> lockIdsByPhoneNumber(String phoneNumber) {
		lockAdvisory(PHONE_LOCK_PREFIX + phoneNumber);
		return findIdsByPhoneNumber(phoneNumber);
	}

	@Query("select c.customerId from Customer c where c.phoneNumber = :phoneNumber")
	List<String> findIdsByPhoneNumber(String phoneNumber);

	/**
	 * Khoá tư vấn (advisory lock) độc quyền theo băm 64 bit của {@code key}, giữ tới hết transaction (phải gọi trong
	 * transaction). Trùng băm giữa hai khoá khác nhau chỉ làm chờ thừa, không sai dữ liệu.
	 *
	 * @return luôn là 1
	 */
	@Query(value = "select count(*) from pg_advisory_xact_lock(hashtextextended(:key, 0))", nativeQuery = true)
	long lockAdvisory(String key);

	/**
	 * Mã lớn nhất có tiền tố cho trước và đúng độ dài (bỏ qua mã sai định dạng từ dữ liệu cũ); xem {@link IdPrefixes}
	 * (chỉ mục text_pattern_ops ở V9).
	 */
	default String findMaxId(String prefix, int length) {
		return findMaxIdInRange(prefix, IdPrefixes.upperBound(prefix), length);
	}

	@Query(value = "select customerID from Customer where customerID ~>=~ :prefix and customerID ~<~ :upper "
			+ "and length(customerID) = :length order by customerID using ~>~ limit 1", nativeQuery = true)
	String findMaxIdInRange(String prefix, String upper, int length);
}
