package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.CashDrop;

public interface CashDropRepository extends JpaRepository<CashDrop, String> {

	@Query("""
			select d from CashDrop d
			join fetch d.createdBy
			join fetch d.approvedBy
			where d.session.sessionId = :sessionId
			order by d.createdAt
			""")
	List<CashDrop> findOfSession(String sessionId);
}
