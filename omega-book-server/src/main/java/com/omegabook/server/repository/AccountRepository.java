package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.omegabook.server.domain.Account;

public interface AccountRepository extends JpaRepository<Account, String> {
}
