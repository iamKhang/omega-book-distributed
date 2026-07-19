package com.omegabook.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Register;

import jakarta.persistence.LockModeType;

public interface RegisterRepository extends JpaRepository<Register, String> {

	@Query("select r from Register r join fetch r.store where r.store.storeId = :storeId order by r.registerId")
	List<Register> findInStore(String storeId);

	@Query("select r from Register r join fetch r.store where r.registerId = :registerId")
	Optional<Register> findWithStore(String registerId);

	/** Khoá quầy tới hết transaction: hai máy mở ca cùng quầy một lúc thì máy sau chờ và thấy ca của máy trước. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Register r where r.registerId = :registerId")
	Optional<Register> findForUpdate(String registerId);

	@Query("select r.registerId from Register r where r.store.storeId = :storeId")
	List<String> findIdsInStore(String storeId);

	boolean existsByStoreStoreIdAndNameIgnoreCase(String storeId, String name);

	boolean existsByStoreStoreIdAndNameIgnoreCaseAndRegisterIdNot(String storeId, String name, String registerId);
}
