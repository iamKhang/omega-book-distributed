package com.omegabook.server.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.DayClose;

public interface DayCloseRepository extends JpaRepository<DayClose, String>, JpaSpecificationExecutor<DayClose> {

	@Query("select d.dayCloseId from DayClose d where d.store.storeId = :storeId and d.businessDate = :businessDate")
	Optional<String> findIdOf(String storeId, LocalDate businessDate);

	@Query("""
			select d from DayClose d
			join fetch d.store
			join fetch d.createdBy
			where d.dayCloseId = :dayCloseId
			""")
	Optional<DayClose> findDetailed(String dayCloseId);
}
