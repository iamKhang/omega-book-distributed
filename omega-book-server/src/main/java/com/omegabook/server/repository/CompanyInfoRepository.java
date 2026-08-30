package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.omegabook.server.domain.CompanyInfo;

public interface CompanyInfoRepository extends JpaRepository<CompanyInfo, Short> {
}
