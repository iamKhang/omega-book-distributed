package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Shift;

public interface ShiftRepository extends JpaRepository<Shift, String> {

	List<Shift> findByAccountIdAndEndedAtIsNull(String accountId);

	boolean existsByShiftIdAndAccountIdAndEndedAtIsNull(String shiftId, String accountId);

	@Query("select s.shiftId from Shift s where s.shiftId like concat(:prefix, '%') order by s.shiftId desc")
	List<String> findIdsWithPrefix(String prefix, Limit limit);
}
