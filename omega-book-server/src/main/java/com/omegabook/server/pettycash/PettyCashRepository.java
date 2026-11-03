package com.omegabook.server.pettycash;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface PettyCashRepository extends JpaRepository<PettyCash, String>, JpaSpecificationExecutor<PettyCash> {

	@Query("""
			select p from PettyCash p
			join fetch p.store
			join fetch p.register
			join fetch p.session
			join fetch p.createdBy
			left join fetch p.approvedBy
			left join fetch p.voidedBy
			where p.pettyCashId = :id
			""")
	Optional<PettyCash> findDetailed(String id);

	@Query("""
			select e from PettyCashEvent e
			join fetch e.employee
			where e.pettyCashId = :id
			order by e.eventId
			""")
	List<PettyCashEvent> findEvents(String id);
}
