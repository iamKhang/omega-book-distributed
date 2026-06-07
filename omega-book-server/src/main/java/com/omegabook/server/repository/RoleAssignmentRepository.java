package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.RoleAssignment;

public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, Long> {

	@Query("select a from RoleAssignment a join fetch a.role left join fetch a.store "
			+ "where a.employee.employeeId = :employeeId")
	List<RoleAssignment> findByEmployee(String employeeId);

	@Query("select a from RoleAssignment a join fetch a.role left join fetch a.store "
			+ "where a.employee.employeeId in :employeeIds")
	List<RoleAssignment> findByEmployees(Collection<String> employeeIds);

	@Query("select a.role.roleId, count(a) from RoleAssignment a group by a.role.roleId")
	List<Object[]> countByRole();

	long countByRoleRoleId(String roleId);

	/** Số nhân viên đang làm việc giữ Quản trị (toàn chuỗi), không tính một người. */
	@Query("select count(distinct a.employee.employeeId) from RoleAssignment a where a.role.admin = true "
			+ "and a.store is null and a.employee.status = true and a.employee.employeeId <> :exceptEmployeeId")
	long countActiveAdminsExcept(String exceptEmployeeId);

	@Query("select count(distinct a.employee.employeeId) from RoleAssignment a where a.role.admin = true "
			+ "and a.store is null and a.employee.status = true")
	long countActiveAdmins();
}
