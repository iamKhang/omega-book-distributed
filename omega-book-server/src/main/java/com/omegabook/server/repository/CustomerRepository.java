package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Customer;

public interface CustomerRepository extends JpaRepository<Customer, String> {

	Optional<Customer> findFirstByPhoneNumberOrderByCustomerIdAsc(String phoneNumber);

	/** Cộng điểm nguyên tử ở CSDL (không đọc - sửa - ghi nên không mất điểm khi bán song song). */
	@Modifying(flushAutomatically = true)
	@Query("update Customer c set c.score = c.score + :points where c.customerId = :customerId")
	int addPoints(String customerId, int points);
}
