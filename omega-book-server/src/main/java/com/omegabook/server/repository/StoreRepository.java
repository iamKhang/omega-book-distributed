package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Store;

import jakarta.persistence.LockModeType;

public interface StoreRepository extends JpaRepository<Store, String> {

	/** Khoá cửa hàng tới hết transaction: mở ca và kết toán ngày của cùng cửa hàng không chen nhau. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Store s where s.storeId = :storeId")
	Optional<Store> findForUpdate(String storeId);
}
