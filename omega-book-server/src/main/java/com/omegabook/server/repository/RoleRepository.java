package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Role;

import jakarta.persistence.LockModeType;

public interface RoleRepository extends JpaRepository<Role, String> {

	@Query("select r from Role r order by r.admin desc, r.name")
	List<Role> findAllOrdered();

	Optional<Role> findByNameIgnoreCase(String name);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Role r where r.roleId = :roleId")
	Optional<Role> findForUpdate(String roleId);

	@Query("select r.roleId from Role r where r.roleId like concat(:prefix, '%') order by r.roleId desc")
	List<String> findIdsWithPrefix(String prefix, Limit limit);
}
