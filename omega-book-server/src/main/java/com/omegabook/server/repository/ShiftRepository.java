package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Shift;

import jakarta.persistence.LockModeType;

public interface ShiftRepository extends JpaRepository<Shift, String>, JpaSpecificationExecutor<Shift> {

	List<Shift> findByAccountIdAndEndedAtIsNull(String accountId);

	boolean existsByShiftIdAndAccountIdAndEndedAtIsNull(String shiftId, String accountId);

	@Query("select s.shiftId from Shift s where s.shiftId like concat(:prefix, '%') order by s.shiftId desc")
	List<String> findIdsWithPrefix(String prefix, Limit limit);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Shift s where s.shiftId = :shiftId")
	Optional<Shift> findForUpdate(String shiftId);
}
