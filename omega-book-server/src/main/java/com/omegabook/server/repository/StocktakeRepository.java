package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.server.domain.Stocktake;

import jakarta.persistence.LockModeType;

public interface StocktakeRepository extends JpaRepository<Stocktake, String>, JpaSpecificationExecutor<Stocktake> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Stocktake s where s.stocktakeId = :stocktakeId")
	Optional<Stocktake> findForUpdate(String stocktakeId);

	boolean existsByStoreStoreIdAndStatus(String storeId, StocktakeStatus status);
}
