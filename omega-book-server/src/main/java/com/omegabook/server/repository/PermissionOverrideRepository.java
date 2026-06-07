package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.PermissionOverride;

public interface PermissionOverrideRepository extends JpaRepository<PermissionOverride, Long> {

	@Query("select o from PermissionOverride o left join fetch o.store where o.employee.employeeId = :employeeId")
	List<PermissionOverride> findByEmployee(String employeeId);
}
