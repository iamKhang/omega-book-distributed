package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.ClientReleaseStatus;
import com.omegabook.server.domain.ClientRelease;

import jakarta.persistence.LockModeType;

public interface ClientReleaseRepository extends JpaRepository<ClientRelease, Long> {

	List<ClientRelease> findByPlatformAndStatus(String platform, ClientReleaseStatus status);

	List<ClientRelease> findByPlatform(String platform);

	List<ClientRelease> findByStatus(ClientReleaseStatus status);

	Optional<ClientRelease> findByPlatformAndVersion(String platform, String version);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from ClientRelease r where r.id = :id")
	Optional<ClientRelease> findForUpdate(Long id);
}
