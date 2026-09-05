package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.RegisterDevice;

import jakarta.persistence.LockModeType;

public interface RegisterDeviceRepository extends JpaRepository<RegisterDevice, Long> {

	@Query("select d from RegisterDevice d join fetch d.register r join fetch d.store where d.tokenHash = :tokenHash")
	Optional<RegisterDevice> findByTokenHash(String tokenHash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select d from RegisterDevice d where d.deviceId = :deviceId")
	Optional<RegisterDevice> findForUpdate(Long deviceId);

	/** Máy của các cửa hàng, mới đăng kí trước. */
	@Query("select d from RegisterDevice d join fetch d.register join fetch d.store s join fetch d.createdBy "
			+ "left join fetch d.lastSeenBy left join fetch d.revokedBy where s.storeId in :storeIds "
			+ "and (:includeRevoked = true or d.revokedAt is null) order by d.createdAt desc, d.deviceId desc")
	List<RegisterDevice> findInStores(Collection<String> storeIds, boolean includeRevoked);
}
