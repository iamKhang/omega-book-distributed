package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.ClientUpdatePolicy;

import jakarta.persistence.LockModeType;

public interface ClientUpdatePolicyRepository extends JpaRepository<ClientUpdatePolicy, String> {

	/** Khoá dòng của nền tảng: phát hành, thu hồi, đổi phiên bản tối thiểu của một nền tảng làm lần lượt. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from ClientUpdatePolicy p where p.platform = :platform")
	Optional<ClientUpdatePolicy> findForUpdate(String platform);
}
