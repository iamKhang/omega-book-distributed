package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.omegabook.server.domain.StockWriteOff;

public interface StockWriteOffRepository extends JpaRepository<StockWriteOff, String>,
		JpaSpecificationExecutor<StockWriteOff> {
}
