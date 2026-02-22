package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Employee;

public interface EmployeeRepository extends JpaRepository<Employee, String> {

	@Query("select e from Employee e left join fetch e.store where e.employeeId = :employeeId")
	Optional<Employee> findWithStore(String employeeId);
}
