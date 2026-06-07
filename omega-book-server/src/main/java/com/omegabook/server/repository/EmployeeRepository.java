package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Employee;

import jakarta.persistence.LockModeType;

public interface EmployeeRepository extends JpaRepository<Employee, String>, JpaSpecificationExecutor<Employee> {

	@Query("select e from Employee e left join fetch e.store where e.employeeId = :employeeId")
	Optional<Employee> findWithStore(String employeeId);

	/** Khoá hồ sơ khi sửa: hai người cùng sửa một nhân viên thì lần lượt. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Employee e where e.employeeId = :employeeId")
	Optional<Employee> findForUpdate(String employeeId);

	@Query("select e.employeeId from Employee e where e.employeeId like concat(:prefix, '%') order by e.employeeId desc")
	List<String> findIdsWithPrefix(String prefix, Limit limit);

	@Query("select e from Employee e left join fetch e.store where e.employeeId in :ids")
	List<Employee> findAllWithStore(List<String> ids);
}
