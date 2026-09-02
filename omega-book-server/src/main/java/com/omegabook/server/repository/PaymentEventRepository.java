package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.PaymentEvent;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {

	@Query("select e from PaymentEvent e where e.attemptId = :attemptId order by e.id")
	List<PaymentEvent> findOfAttempt(String attemptId);

	@Query("select count(e) from PaymentEvent e where e.attemptId = :attemptId and e.kind = :kind")
	long countOfKind(String attemptId, String kind);
}
