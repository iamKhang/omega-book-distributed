package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.omegabook.server.domain.Store;

public interface StoreRepository extends JpaRepository<Store, String> {
}
